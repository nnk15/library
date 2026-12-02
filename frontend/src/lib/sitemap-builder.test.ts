import assert from 'node:assert/strict';
import test from 'node:test';
import { buildSitemapEntries } from './sitemap-builder.ts';

test('buildSitemapEntries includes all 601+ published books across all pages without 50-page truncation', async () => {
  const totalBooks = 605;
  const pageSize = 12; // Simulate 51 pages even when server returns 12/page

  const entries = await buildSitemapEntries('https://library.example.com', async (page) => {
    const start = (page - 1) * pageSize;
    const end = Math.min(start + pageSize, totalBooks);
    const data = [];
    for (let i = start; i < end; i += 1) {
      data.push({
        slug: `book-${i + 1}`,
        latestChapterAt: '2026-12-01T10:00:00Z',
      });
    }
    return {
      ok: true,
      data,
      hasNextPage: end < totalBooks,
    };
  });

  // 6 static routes + all 605 book routes = 611 entries
  assert.equal(entries.length, 6 + totalBooks);
  assert.equal(entries[entries.length - 1]?.url, 'https://library.example.com/books/book-605');
});

test('buildSitemapEntries throws when backend returns 503 instead of returning 200 with only static URLs', async () => {
  await assert.rejects(
    () =>
      buildSitemapEntries('https://library.example.com', async () => ({
        ok: false,
        status: 503,
        code: 'SERVICE_UNAVAILABLE',
        message: 'Backend unavailable',
      })),
    /HTTP 503/,
  );
});
