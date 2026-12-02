import assert from 'node:assert/strict';
import test from 'node:test';
import { ApiClientError } from './api-client.ts';
import { formatLogoutError, getSessionState } from './auth-client.ts';
import { safeNextPath } from './auth-redirect.ts';
import { loginSchema, registerSchema } from './auth-schemas.ts';

test('safeNextPath blocks open redirect vectors for both reader and admin', () => {
  const attacks = [
    'https://evil.example.com',
    'http://evil.example.com/books',
    '//evil.example.com/books',
    '///evil.example.com',
    '/\\evil.example.com',
    'javascript:alert(1)',
    '/books\r\nSet-Cookie: evil=1',
    '   ',
    '',
    null,
    undefined,
  ];

  for (const vector of attacks) {
    assert.equal(safeNextPath(vector, 'reader'), '/', `reader should block ${String(vector)}`);
    assert.equal(safeNextPath(vector, 'admin'), '/admin', `admin should block ${String(vector)}`);
  }
});

test('safeNextPath prevents login/register redirect loops', () => {
  assert.equal(safeNextPath('/login', 'reader'), '/');
  assert.equal(safeNextPath('/register', 'reader'), '/');
  assert.equal(safeNextPath('/admin/login', 'admin'), '/admin');
});

test('safeNextPath enforces role-based route allowlists (UF-05 & UF-12)', () => {
  // Reader valid internal paths
  assert.equal(safeNextPath('/books/de-men?page=2#toc', 'reader'), '/books/de-men?page=2#toc');
  assert.equal(safeNextPath('/account/bookshelf', 'reader'), '/account/bookshelf');
  assert.equal(safeNextPath('/about', 'reader'), '/about');

  // Reader blocked from /admin/* or /api/*
  assert.equal(safeNextPath('/admin', 'reader'), '/');
  assert.equal(safeNextPath('/admin/books', 'reader'), '/');
  assert.equal(safeNextPath('/api/v1/auth/me', 'reader'), '/');

  // Admin ignores /account/* and redirects to /admin, but keeps valid /admin/* paths
  assert.equal(safeNextPath('/account/bookshelf', 'admin'), '/admin');
  assert.equal(safeNextPath('/account/profile', 'admin'), '/admin');
  assert.equal(safeNextPath('/books/de-men', 'admin'), '/admin');
  assert.equal(safeNextPath('/admin', 'admin'), '/admin');
  assert.equal(safeNextPath('/admin/books?status=draft', 'admin'), '/admin/books?status=draft');
});

test('loginSchema and registerSchema validate inputs according to BR-02', () => {
  assert.equal(loginSchema.safeParse({ email: 'reader@example.com', password: 'x' }).success, true);
  assert.equal(loginSchema.safeParse({ email: 'not-an-email', password: 'x' }).success, false);

  const okReg = registerSchema.safeParse({
    displayName: 'Nguyễn Minh',
    email: 'minh@example.com',
    password: 'StrongPassword!2026',
    confirmPassword: 'StrongPassword!2026',
  });
  assert.equal(okReg.success, true);

  const shortPw = registerSchema.safeParse({
    displayName: 'Nguyễn Minh',
    email: 'minh@example.com',
    password: 'short',
    confirmPassword: 'short',
  });
  assert.equal(shortPw.success, false);

  const mismatch = registerSchema.safeParse({
    displayName: 'Nguyễn Minh',
    email: 'minh@example.com',
    password: 'StrongPassword!2026',
    confirmPassword: 'DifferentPassword!2026',
  });
  assert.equal(mismatch.success, false);
});

test('formatLogoutError returns actionable retry guidance on failure (UF-06)', () => {
  const apiErr = new ApiClientError(503, 'SERVICE_UNAVAILABLE', 'Máy chủ tạm ngắt kết nối.');
  const apiMsg = formatLogoutError(apiErr);
  assert.match(apiMsg, /Máy chủ tạm ngắt kết nối/);
  assert.match(apiMsg, /thử đăng xuất lại/i);

  const networkMsg = formatLogoutError(new TypeError('Failed to fetch'));
  assert.match(networkMsg, /thử lại/i);
  assert.match(networkMsg, /chưa bị hủy/i);
});

test('getSessionState distinguishes 503 backend outages from 401 guest state', async () => {
  const originalFetch = globalThis.fetch;
  try {
    globalThis.fetch = (async () =>
      new Response(
        JSON.stringify({
          error: { code: 'SERVICE_UNAVAILABLE', message: 'Backend tạm gián đoạn.' },
        }),
        { status: 503, headers: { 'content-type': 'application/json' } },
      )) as unknown as typeof fetch;

    const unavailable = await getSessionState();
    assert.equal(unavailable.status, 'unavailable');
    assert.equal(unavailable.user, null);
    assert.match(unavailable.errorMessage ?? '', /Backend tạm gián đoạn/);

    globalThis.fetch = (async () =>
      new Response(
        JSON.stringify({
          error: { code: 'UNAUTHENTICATED', message: 'Chưa đăng nhập.' },
        }),
        { status: 401, headers: { 'content-type': 'application/json' } },
      )) as unknown as typeof fetch;

    const guest = await getSessionState();
    assert.equal(guest.status, 'guest');
    assert.equal(guest.errorMessage, null);
  } finally {
    globalThis.fetch = originalFetch;
  }
});
