import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const origin = 'https://library.example';
const path = '/books/sach/chapters/mot';
const chapter = {
  bookSlug: 'sach', chapterSlug: 'mot', bookTitle: 'Sách', authorName: 'Tác giả',
  chapterNumber: 1, title: 'Mở đầu', content: 'Văn bản <script>alert(1)</script>',
  previousChapter: null, nextChapter: { chapterSlug: 'hai', chapterNumber: 2, title: 'Phần 2' },
};

function setup() {
  const listeners = new Map<string, (event: Record<string, unknown>) => void>();
  const cache = new Map<string, Response>();
  const requests: [string, RequestInit | undefined][] = [];
  let offline = false;
  let published = true;
  let upstreamFailed = false;
  vm.runInNewContext(readFileSync(new URL('../../public/sw.js', import.meta.url), 'utf8'), {
    URL, Date, Response, TextDecoder, encodeURIComponent,
    self: {
      location: { origin },
      addEventListener: (name: string, listener: (event: Record<string, unknown>) => void) => listeners.set(name, listener),
    },
    caches: {
      open: async () => ({
        put: async (key: string, value: Response) => cache.set(key, value),
        match: async (key: string) => cache.get(key)?.clone(),
        delete: async (key: string) => cache.delete(key),
        keys: async () => [...cache.keys()].map((url) => ({ url })),
      }),
    },
    fetch: async (request: string | Request, init?: RequestInit) => {
      const url = typeof request === 'string' ? request : request.url;
      requests.push([url, init]);
      if (offline) throw new Error('Offline');
      if (!published) return new Response(null, { status: 404 });
      if (upstreamFailed) return new Response('<div data-library-chapter-unavailable="true">Service unavailable</div>', {
        headers: { 'content-type': 'text/html' },
      });
      return Response.json({ data: { ...chapter, privateNote: 'Should never be cached' } });
    },
  });
  return {
    requests, cache,
    disconnect: () => { offline = true; },
    hide: () => { published = false; },
    failUpstream: () => { upstreamFailed = true; },
    message(bookSlug: string, chapterSlug: string) {
      return new Promise((resolve) => listeners.get('message')?.({
        source: { url: origin + path }, data: { type: 'CACHE_PUBLIC_CHAPTER', bookSlug, chapterSlug },
        ports: [{ postMessage: resolve }], waitUntil: () => {},
      }));
    },
    navigate(pathname: string, mode = 'navigate', method = 'GET') {
      let result: Promise<Response> | undefined;
      listeners.get('fetch')?.({ request: { url: origin + pathname, method, mode }, respondWith: (p: Promise<Response>) => { result = p; } });
      return result;
    },
  };
}

test('offline worker only fetches and stores public chapter fields and escapes chapter HTML', async () => {
  const worker = setup();
  assert.equal((await worker.message('sach', 'mot') as { saved: boolean }).saved, true);
  assert.equal(worker.requests[0][0], `${origin}/api/v1${path}`);
  assert.equal(worker.requests[0][1]?.credentials, 'omit');
  const cached = await worker.cache.get(`${origin}${path}`)?.clone().text();
  assert.ok(!cached?.includes('Should never be cached'));
  worker.disconnect();
  const response = await worker.navigate(path);
  assert.equal(response?.status, 200);
  const body = await response?.text();
  assert.match(body ?? '', /Văn bản &lt;script&gt;alert\(1\)&lt;\/script&gt;/);
  assert.equal((await worker.navigate('/books/sach/chapters/chua-luu'))?.status, 503);
});

test('offline chapter worker ignores account/API routes and forgets chapters with a live 404', async () => {
  const worker = setup();
  assert.equal((await worker.message('../account', 'mot') as { saved: boolean }).saved, false);
  assert.equal(worker.requests.length, 0);
  assert.equal(worker.navigate('/account/notes'), undefined);
  assert.equal(worker.navigate('/admin'), undefined);
  assert.equal(worker.navigate('/api/v1/auth/me', 'cors'), undefined);
  assert.equal(worker.navigate('/api/v1/account/reading/notes', 'cors'), undefined);
  await worker.message('sach', 'mot');
  worker.hide();
  assert.equal((await worker.navigate(path))?.status, 404);
  worker.disconnect();
  assert.equal((await worker.navigate(path))?.status, 503);
});

test('offline worker serves a saved chapter when the Next document reports an upstream outage', async () => {
  const worker = setup();
  await worker.message('sach', 'mot');
  worker.failUpstream();
  const response = await worker.navigate(path);
  assert.match(await response?.text() ?? '', /Đang đọc bản đã lưu/);
});
