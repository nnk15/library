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
});
