const CACHE_NAME = 'library-public-chapters-v1';
const CACHE_PREFIX = 'library-public-chapters-';
const MAX_CHAPTERS = 20;
const EXPIRATION_MS = 30 * 24 * 60 * 60 * 1_000;
const DOCUMENT_PROBE_BYTES = 128 * 1024;
const SLUG = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
const CHAPTER_PATH = /^\/books\/([a-z0-9-]+)\/chapters\/([a-z0-9-]+)\/?$/;
const ORIGIN = self.location.origin;

self.addEventListener('install', (event) => {
  event.waitUntil(self.skipWaiting());
});

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    const obsolete = (await caches.keys()).filter((name) => name.startsWith(CACHE_PREFIX) && name !== CACHE_NAME);
    await Promise.all(obsolete.map((name) => caches.delete(name)));
    await self.clients.claim();
  })());
});

function validSlug(value) {
  return typeof value === 'string' && value.length <= 280 && SLUG.test(value);
}

function chapterPath(bookSlug, chapterSlug) {
  return `/books/${bookSlug}/chapters/${chapterSlug}`;
}

function chapterReference(bookSlug, chapter, direction) {
  const link = chapter[direction];
  if (!validSlug(link?.chapterSlug) || !Number.isSafeInteger(link.chapterNumber)) return null;
  return { path: chapterPath(bookSlug, link.chapterSlug), number: link.chapterNumber };
}

async function rememberChapter(bookSlug, chapterSlug) {
  if (!validSlug(bookSlug) || !validSlug(chapterSlug)) return false;
  const path = chapterPath(bookSlug, chapterSlug);
  const response = await fetch(`${ORIGIN}/api/v1${path}`, {
    credentials: 'omit', cache: 'no-store', redirect: 'error', headers: { Accept: 'application/json' },
  });
  const cache = await caches.open(CACHE_NAME);
  const key = `${ORIGIN}${path}`;
  if (response.status === 404 || response.status === 410) await cache.delete(key);
  if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) return false;
  const { data } = await response.json();
  if (!data || data.bookSlug !== bookSlug || data.chapterSlug !== chapterSlug
    || !Number.isSafeInteger(data.chapterNumber)
    || !['title', 'bookTitle', 'authorName', 'content'].every((field) => typeof data[field] === 'string')) return false;
  await cache.put(key, Response.json({
    savedAt: Date.now(), path, title: data.title, number: data.chapterNumber,
    book: data.bookTitle, author: data.authorName, content: data.content,
    previous: chapterReference(bookSlug, data, 'previousChapter'),
    next: chapterReference(bookSlug, data, 'nextChapter'),
  }));
  const entries = await cachedChapters(cache);
  await Promise.all(entries.slice(MAX_CHAPTERS).map((entry) => cache.delete(`${ORIGIN}${entry.path}`)));
  return true;
}

self.addEventListener('message', (event) => {
  const info = event.data;
  if (info?.type !== 'CACHE_PUBLIC_CHAPTER' || !event.source?.url || new URL(event.source.url).origin !== ORIGIN) return;
  event.waitUntil(rememberChapter(info.bookSlug, info.chapterSlug)
    .catch(() => false)
    .then((saved) => event.ports[0]?.postMessage({ saved })));
});

async function cachedChapter(cache, key) {
  const entry = await (await cache.match(key))?.json();
  if (entry && entry.savedAt >= Date.now() - EXPIRATION_MS) return entry;
  if (entry) await cache.delete(key);
  return null;
}

async function cachedChapters(cache) {
  const entries = await Promise.all((await cache.keys()).map(({ url }) => cachedChapter(cache, url)));
  return entries.filter(Boolean).sort((left, right) => right.savedAt - left.savedAt);
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (character) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  })[character]);
}

function page(title, content, status = 200) {
  return new Response(`<!doctype html>
<html lang="vi"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#315c4c"><title>${escapeHtml(title)} | Library</title>
<style>
  *{box-sizing:border-box}body{margin:0;background:#f9f3e6;color:#30271e;font:18px/1.65 system-ui,sans-serif}
  header,main{max-width:48rem;margin:auto;padding:1rem 1.5rem}header{display:flex;gap:1.5rem;flex-wrap:wrap;border-bottom:1px solid #c3b398}
  a{color:#245442}a:focus-visible{outline:2px solid currentColor;outline-offset:4px}h1{font:700 2rem/1.2 Georgia,serif}
  article{font:1.25rem/1.8 Georgia,serif;white-space:pre-wrap;overflow-wrap:anywhere}li{margin-block:0.75rem}
  nav{display:flex;gap:1.25rem;flex-wrap:wrap}small{display:block}
  @media(prefers-color-scheme:dark){body{background:#211a15;color:#faeed9}a{color:#9bd2b9}}
</style></head>
<body><header><a href="/">Library</a><a href="/offline">Chương đã lưu</a></header><main>${content}</main></body></html>`, {
    status,
    headers: {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store',
      'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'",
    },
  });
}

async function offlineLibrary(unavailable = false) {
  const cache = await caches.open(CACHE_NAME);
  const entries = await cachedChapters(cache);
  const list = entries.map((entry) => `<li><a href="${escapeHtml(entry.path)}">${escapeHtml(entry.book)} · Chương ${entry.number} — ${escapeHtml(entry.title)}</a><small>${escapeHtml(entry.author)}</small></li>`);
  return page('Chương đã lưu', `<h1>Chương đã lưu</h1>${unavailable ? '<p>Chương này chưa được lưu trên thiết bị. Kết nối mạng để mở chương.</p>' : ''}${list.length ? `<ul>${list.join('')}</ul>` : '<p>Chưa có chương nào được lưu. Mở một chương khi có mạng để đọc lại tại đây.</p>'}`, unavailable ? 503 : 200);
}

function offlineChapter(entry) {
  const link = (item, label) => item ? `<a href="${escapeHtml(item.path)}">${label} ${item.number}</a>` : '';
  return page(entry.title, `<p>Đang đọc bản đã lưu · ${escapeHtml(entry.book)} · ${escapeHtml(entry.author)}</p>
<h1>Chương ${entry.number} — ${escapeHtml(entry.title)}</h1><article>${escapeHtml(entry.content)}</article>
<nav aria-label="Điều hướng chương">${link(entry.previous, '← Chương')}${link(entry.next, 'Chương →')}</nav>`);
}

async function readerUnavailable(response) {
  if (!response.headers.get('content-type')?.includes('text/html')) return false;
  const reader = response.clone().body?.getReader();
  if (!reader) return false;
  const decoder = new TextDecoder();
  let text = '';
  let bytes = 0;
  try {
    while (bytes < DOCUMENT_PROBE_BYTES) {
      const { done, value } = await reader.read();
      if (done) break;
      const prefix = value.subarray(0, DOCUMENT_PROBE_BYTES - bytes);
      bytes += prefix.byteLength;
      text += decoder.decode(prefix, { stream: true });
      if (text.includes('<div data-library-chapter-unavailable="true"')) return true;
      if (text.includes('<div data-library-chapter-ready="true"')) return false;
    }
    return false;
  } finally {
    // The untouched branch of the stream still belongs to the browser.
    void reader.cancel().catch(() => {});
  }
}

async function navigate(request, path) {
  if (path === '/offline') return offlineLibrary();
  const match = CHAPTER_PATH.exec(path);
  const key = match ? ORIGIN + chapterPath(match[1], match[2]) : null;
  try {
    const response = await fetch(request);
    if (key && (response.status === 404 || response.status === 410)) {
      await (await caches.open(CACHE_NAME)).delete(key).catch(() => {});
    }
    if (response.status < 500) {
      if (!key || response.status !== 200 || !(await readerUnavailable(response))) return response;
      const entry = await cachedChapter(await caches.open(CACHE_NAME), key).catch(() => null);
      return entry ? offlineChapter(entry) : response;
    }
  } catch {
    // The connection can fail even when the browser still reports online.
  }
  if (key) {
    const entry = await cachedChapter(await caches.open(CACHE_NAME), key);
    if (entry) return offlineChapter(entry);
  }
  return offlineLibrary(Boolean(key));
}

self.addEventListener('fetch', (event) => {
  const request = event.request;
  if (request.method !== 'GET' || request.mode !== 'navigate') return;
  const { origin, pathname } = new URL(request.url);
  if (origin !== ORIGIN || (pathname !== '/' && pathname !== '/offline' && !CHAPTER_PATH.test(pathname))) return;
  event.respondWith(navigate(request, pathname).catch(() => page('Chương đã lưu',
    '<h1>Chương đã lưu</h1><p>Không thể mở bộ nhớ ngoại tuyến của thiết bị. Kết nối mạng để tiếp tục.</p>', 503)));
});
