import assert from 'node:assert/strict';
import { afterEach, describe, it } from 'node:test';
import { ApiClientError, apiFetch } from './api-client.ts';

const originalFetch = globalThis.fetch;

describe('apiFetch', () => {
  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it('returns typed data on valid JSON 200', async () => {
    globalThis.fetch = async () =>
      new Response(JSON.stringify({ data: { status: 'ok' } }), {
        status: 200,
        headers: { 'content-type': 'application/json' },
      });

    const res = await apiFetch<{ status: string }>('/system/ping');
    assert.equal(res.data.status, 'ok');
  });

  it('throws INVALID_RESPONSE on 200 with HTML body instead of returning null', async () => {
    globalThis.fetch = async () =>
      new Response('<html><body>Error page</body></html>', {
        status: 200,
        headers: { 'content-type': 'text/html' },
      });

    await assert.rejects(
      () => apiFetch('/system/ping'),
      (err: unknown) => {
        assert.ok(err instanceof ApiClientError);
        assert.equal(err.status, 200);
        assert.equal(err.code, 'INVALID_RESPONSE');
        return true;
      },
    );
  });

  it('throws ApiClientError with backend error code on 405', async () => {
    globalThis.fetch = async () =>
      new Response(
        JSON.stringify({ error: { code: 'METHOD_NOT_ALLOWED', message: 'Không hỗ trợ.' } }),
        { status: 405, headers: { 'content-type': 'application/json' } },
      );

    await assert.rejects(
      () => apiFetch('/system/ping', { method: 'POST' }),
      (err: unknown) => {
        assert.ok(err instanceof ApiClientError);
        assert.equal(err.status, 405);
        assert.equal(err.code, 'METHOD_NOT_ALLOWED');
        return true;
      },
    );
  });
});
