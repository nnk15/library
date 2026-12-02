import assert from 'node:assert/strict';
import test from 'node:test';
import {
  buildOpenLibraryCoverUrl,
  buildOpenLibrarySearchUrl,
  parseOpenLibraryCandidates,
  searchOpenLibraryCovers,
} from './openlibrary-client.ts';

test('buildOpenLibraryCoverUrl constructs valid HTTPS covers.openlibrary.org URLs', () => {
  assert.equal(
    buildOpenLibraryCoverUrl(12345, 'L'),
    'https://covers.openlibrary.org/b/id/12345-L.jpg',
  );
  assert.equal(
    buildOpenLibraryCoverUrl(12345, 'M', { defaultFalse: true }),
    'https://covers.openlibrary.org/b/id/12345-M.jpg?default=false',
  );
});

test('buildOpenLibrarySearchUrl builds title/author or free-text query and ignores placeholder author', () => {
  const byTitleAndAuthor = buildOpenLibrarySearchUrl({
    title: 'Pride and Prejudice',
    author: 'Jane Austen',
    limit: 10,
  });
  assert.ok(byTitleAndAuthor);
  const parsed1 = new URL(byTitleAndAuthor);
  assert.equal(parsed1.origin, 'https://openlibrary.org');
  assert.equal(parsed1.pathname, '/search.json');
  assert.equal(parsed1.searchParams.get('title'), 'Pride and Prejudice');
  assert.equal(parsed1.searchParams.get('author'), 'Jane Austen');
  assert.equal(parsed1.searchParams.get('limit'), '10');

  const ignoreAnon = buildOpenLibrarySearchUrl({
    title: 'Thánh Gióng',
    author: 'Khuyết danh',
  });
  assert.ok(ignoreAnon);
  const parsed2 = new URL(ignoreAnon);
  assert.equal(parsed2.searchParams.get('title'), 'Thánh Gióng');
  assert.equal(parsed2.searchParams.get('author'), null);

  assert.equal(buildOpenLibrarySearchUrl({ title: '   ', author: 'Khuyết danh' }), null);
});

test('parseOpenLibraryCandidates deduplicates cover_i, filters invalid entries, and maps HTTPS URLs', () => {
  const candidates = parseOpenLibraryCandidates({
    docs: [
      { title: 'No Cover Book', author_name: ['Author A'] },
      { title: 'Dracula', author_name: ['Bram Stoker'], cover_i: 8231856, first_publish_year: 1897 },
      { title: 'Dracula Duplicate', author_name: ['Bram Stoker'], cover_i: 8231856, first_publish_year: 1901 },
      { title: 'Invalid Cover', cover_i: -10 },
      { title: 'Frankenstein', author_name: ['Mary Shelley'], cover_i: 12752093, first_publish_year: 1818 },
    ],
  });

  assert.equal(candidates.length, 2);
  assert.deepEqual(candidates[0], {
    coverId: 8231856,
    title: 'Dracula',
    authorName: 'Bram Stoker',
    firstPublishYear: 1897,
    previewUrl: 'https://covers.openlibrary.org/b/id/8231856-M.jpg?default=false',
    coverUrl: 'https://covers.openlibrary.org/b/id/8231856-L.jpg',
  });
  assert.equal(candidates[1]?.coverId, 12752093);
});

test('searchOpenLibraryCovers parses JSON from fetch and throws clear message on HTTP errors', async () => {
  const mockOkFetch: typeof fetch = async () =>
    new Response(
      JSON.stringify({
        docs: [{ title: 'Jane Eyre', author_name: ['Charlotte Brontë'], cover_i: 1234, first_publish_year: 1847 }],
      }),
      { status: 200, headers: { 'Content-Type': 'application/json' } },
    );

  const ok = await searchOpenLibraryCovers({ query: 'Jane Eyre' }, mockOkFetch);
  assert.equal(ok.length, 1);
  assert.equal(ok[0]?.coverUrl, 'https://covers.openlibrary.org/b/id/1234-L.jpg');

  const mockFailFetch: typeof fetch = async () => new Response('Unavailable', { status: 503 });
  await assert.rejects(
    () => searchOpenLibraryCovers({ query: 'Jane Eyre' }, mockFailFetch),
    /HTTP 503/,
  );
});
