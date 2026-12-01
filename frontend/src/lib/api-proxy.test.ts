import assert from 'node:assert/strict';
import { afterEach, describe, it } from 'node:test';
import { forwardApiRequest } from './api-proxy.ts';

const originalFetch = globalThis.fetch;

describe('forwardApiRequest (thin API proxy)', () => {
  afterEach(() => {
    globalThis.fetch = originalFetch;
    delete process.env.BACKEND_URL;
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
});
