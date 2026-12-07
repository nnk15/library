import assert from 'node:assert/strict';
import { afterEach, describe, it } from 'node:test';
import { forwardApiRequest, signProxyClientIp } from './api-proxy.ts';

const originalFetch = globalThis.fetch;

describe('forwardApiRequest (thin API proxy)', () => {
  afterEach(() => {
    globalThis.fetch = originalFetch;
    delete process.env.BACKEND_URL;
    delete process.env.PROXY_SHARED_SECRET;
    delete process.env.VERCEL;
  });

  it('returns 504 JSON when timeout occurs while reading response body', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';
    const timeoutErr = new DOMException('The operation timed out', 'TimeoutError');

    globalThis.fetch = (async () => ({
      status: 200,
      headers: new Headers({ 'content-type': 'application/json' }),
      arrayBuffer: async () => {
        throw timeoutErr;
      },
    })) as unknown as typeof fetch;

    const req = new Request('http://localhost:3000/api/v1/system/ping');
    const res = await forwardApiRequest(req, ['system', 'ping']);

    assert.equal(res.status, 504);
    const body = (await res.json()) as { error: { code: string } };
    assert.equal(body.error.code, 'SERVICE_UNAVAILABLE');
  });

  it('rejects path traversal segments with 400 BAD_REQUEST', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';
    const req = new Request('http://localhost:3000/api/v1/secret');
    const res = await forwardApiRequest(req, ['..', 'secret']);

    assert.equal(res.status, 400);
    const body = (await res.json()) as { error: { code: string } };
    assert.equal(body.error.code, 'BAD_REQUEST');
  });

  it('forwards only safe relative browser redirects from the Google callback', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';
    const callback = new Request('http://localhost:3000/api/v1/auth/google/callback?state=one&code=two');
    let location = '/books/de-men?page=2';
    globalThis.fetch = (async () => new Response(null, {
      status: 303,
      headers: { location, 'set-cookie': 'library_session=rotated; HttpOnly; Path=/' },
    })) as typeof fetch;

    const valid = await forwardApiRequest(callback, ['auth', 'google', 'callback']);
    assert.equal(valid.status, 303);
    assert.equal(valid.headers.get('location'), location);
    assert.match(valid.headers.get('set-cookie') ?? '', /library_session=rotated/);
    assert.equal(valid.headers.get('referrer-policy'), 'no-referrer');

    const otherRoute = await forwardApiRequest(callback, ['auth', 'other']);
    assert.equal(otherRoute.headers.get('location'), null);

    for (const unsafe of ['//evil.example', '/\\evil.example', 'https://evil.example']) {
      location = unsafe;
      const blocked = await forwardApiRequest(callback, ['auth', 'google', 'callback']);
      assert.equal(blocked.status, 502);
      assert.equal(blocked.headers.get('location'), null);
    }
  });

  it('forwards Referer and Origin, signs real client IP with HMAC, and strips spoofed proxy headers', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';
    process.env.PROXY_SHARED_SECRET = 'test-proxy-shared-secret-32-chars-minimum';

    let capturedHeaders: Headers | null = null;
    globalThis.fetch = (async (_url: string | URL | Request, init?: RequestInit) => {
      capturedHeaders = new Headers(init?.headers);
      return {
        status: 200,
        headers: new Headers({ 'content-type': 'application/json' }),
        arrayBuffer: async () => new TextEncoder().encode('{"data":{"ok":true}}').buffer,
      };
    }) as unknown as typeof fetch;

    const req = new Request('http://localhost:3000/api/v1/auth/login', {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        origin: 'http://localhost:3000',
        referer: 'http://localhost:3000/login',
        'x-csrf-token': 'csrf-123',
        // Edge header from reverse proxy (IPv4-mapped IPv6)
        'x-forwarded-for': '::ffff:203.0.113.42, 10.0.0.1',
        // Attacker-supplied spoofed internal headers must be overwritten/stripped
        'x-library-client-ip': '198.51.100.99',
        'x-library-proxy-auth': 'spoofed-signature',
      },
      body: JSON.stringify({ email: 'a@example.com', password: 'secret' }),
    });

    const res = await forwardApiRequest(req, ['auth', 'login']);
    assert.equal(res.status, 200);
    assert.ok(capturedHeaders);
    const forwarded = capturedHeaders as Headers;
    assert.equal(forwarded.get('origin'), 'http://localhost:3000');
    assert.equal(forwarded.get('referer'), 'http://localhost:3000/login');
    assert.equal(forwarded.get('x-csrf-token'), 'csrf-123');
    assert.equal(forwarded.get('x-library-client-ip'), '203.0.113.42');
    assert.equal(
      forwarded.get('x-library-proxy-auth'),
      signProxyClientIp('203.0.113.42', process.env.PROXY_SHARED_SECRET),
    );
  });

  it('strips spoofed x-library-* headers when PROXY_SHARED_SECRET is not configured', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';

    let capturedHeaders: Headers | null = null;
    globalThis.fetch = (async (_url: string | URL | Request, init?: RequestInit) => {
      capturedHeaders = new Headers(init?.headers);
      return {
        status: 200,
        headers: new Headers({ 'content-type': 'application/json' }),
        arrayBuffer: async () => new TextEncoder().encode('{"data":{"ok":true}}').buffer,
      };
    }) as unknown as typeof fetch;

    const req = new Request('http://localhost:3000/api/v1/system/ping', {
      headers: {
        'x-library-client-ip': '198.51.100.99',
        'x-library-proxy-auth': 'forged',
      },
    });

    await forwardApiRequest(req, ['system', 'ping']);
    assert.ok(capturedHeaders);
    const forwarded = capturedHeaders as Headers;
    assert.equal(forwarded.get('x-library-client-ip'), null);
    assert.equal(forwarded.get('x-library-proxy-auth'), null);
  });

  it('ignores spoofed x-vercel-forwarded-for off Vercel and uses it when VERCEL=1', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';
    process.env.PROXY_SHARED_SECRET = 'test-proxy-shared-secret-32-chars-minimum';

    let capturedHeaders: Headers | null = null;
    globalThis.fetch = (async (_url: string | URL | Request, init?: RequestInit) => {
      capturedHeaders = new Headers(init?.headers);
      return {
        status: 200,
        headers: new Headers({ 'content-type': 'application/json' }),
        arrayBuffer: async () => new TextEncoder().encode('{"data":{"ok":true}}').buffer,
      };
    }) as unknown as typeof fetch;

    // Self-hosted (VERCEL unset): must use X-Real-IP and ignore spoofed X-Vercel-Forwarded-For
    const reqSelfHost = new Request('http://localhost:3000/api/v1/system/ping', {
      headers: {
        'x-vercel-forwarded-for': '198.51.100.77',
        'x-real-ip': '203.0.113.55',
      },
    });
    await forwardApiRequest(reqSelfHost, ['system', 'ping']);
    assert.equal((capturedHeaders as unknown as Headers).get('x-library-client-ip'), '203.0.113.55');

    // Vercel runtime (VERCEL=1): prefers authoritative X-Vercel-Forwarded-For
    process.env.VERCEL = '1';
    const reqVercel = new Request('http://localhost:3000/api/v1/system/ping', {
      headers: {
        'x-vercel-forwarded-for': '198.51.100.77',
        'x-real-ip': '203.0.113.55',
      },
    });
    await forwardApiRequest(reqVercel, ['system', 'ping']);
    assert.equal((capturedHeaders as unknown as Headers).get('x-library-client-ip'), '198.51.100.77');
  });

  it('rejects oversized bodies (> 3 MiB) with 413 FILE_TOO_LARGE and passes nosniff for media', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';

    let fetchCalled = false;
    globalThis.fetch = (async () => {
      fetchCalled = true;
      return {
        status: 200,
        headers: new Headers({
          'content-type': 'image/jpeg',
          'x-content-type-options': 'nosniff',
          'cache-control': 'public, max-age=31536000, immutable',
        }),
        arrayBuffer: async () => new Uint8Array([0xff, 0xd8, 0xff, 0xe0]).buffer,
      };
    }) as unknown as typeof fetch;

    const oversizedReq = new Request('http://localhost:3000/api/v1/admin/books/1/cover', {
      method: 'PUT',
      headers: { 'content-length': String(3 * 1024 * 1024 + 1) },
      body: 'stub',
    });
    const tooLargeRes = await forwardApiRequest(oversizedReq, ['admin', 'books', '1', 'cover']);
    assert.equal(tooLargeRes.status, 413);
    assert.equal(fetchCalled, false);
    const tooLargeBody = (await tooLargeRes.json()) as { error: { code: string } };
    assert.equal(tooLargeBody.error.code, 'FILE_TOO_LARGE');

    const mediaReq = new Request('http://localhost:3000/api/v1/media/covers/test.jpg', {
      method: 'GET',
    });
    const mediaRes = await forwardApiRequest(mediaReq, ['media', 'covers', 'test.jpg']);
    assert.equal(mediaRes.status, 200);
    assert.equal(mediaRes.headers.get('content-type'), 'image/jpeg');
    assert.equal(mediaRes.headers.get('x-content-type-options'), 'nosniff');
    assert.equal(mediaRes.headers.get('cache-control'), 'public, max-age=31536000, immutable');
  });

  it('cancels chunked request stream early on > 3 MiB without Content-Length header', async () => {
    process.env.BACKEND_URL = 'http://localhost:8080';

    let fetchCalled = false;
    globalThis.fetch = (async () => {
      fetchCalled = true;
      return new Response('{}', { status: 200 });
    }) as unknown as typeof fetch;

    const totalPlannedChunks = 10; // 10 x 512 KiB = 5 MiB total
    let chunksPulled = 0;
    let streamCancelled = false;

    const stream = new ReadableStream<Uint8Array>({
      pull(controller) {
        if (chunksPulled >= totalPlannedChunks) {
          controller.close();
          return;
        }
        chunksPulled += 1;
        controller.enqueue(new Uint8Array(512 * 1024));
      },
      cancel() {
        streamCancelled = true;
      },
    });

    const chunkedReq = new Request('http://localhost:3000/api/v1/admin/books/1/cover', {
      method: 'PUT',
      headers: { 'content-type': 'multipart/form-data; boundary=test' },
      body: stream,
      duplex: 'half',
    } as RequestInit);

    const res = await forwardApiRequest(chunkedReq, ['admin', 'books', '1', 'cover']);
    assert.equal(res.status, 413);
    assert.equal(fetchCalled, false);
    assert.equal(streamCancelled, true);
    // 6 x 512 KiB = 3 MiB; the 7th chunk pushes over 3 MiB and cancels before pulling chunks 8..10
    assert.ok(chunksPulled <= 7, `Expected stream to abort at <= 7 chunks, got ${chunksPulled}`);
  });
});
