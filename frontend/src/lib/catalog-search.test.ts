import assert from 'node:assert/strict';
import test from 'node:test';
import { catalogSort, searchSuggestions } from './catalog-search.ts';

test('selects published-catalog ordering options from query parameters', () => {
  assert.equal(catalogSort('rating'), 'rating');
  assert.equal(catalogSort('views'), 'views');
  assert.equal(catalogSort('chapters'), 'chapters');
  assert.equal(catalogSort('views desc'), 'latest');
});

test('suggests matching authors once and preserves book links', () => {
  const matches = searchSuggestions('nam cao', [
    { slug: 'lao-hac', title: 'Lão Hạc', authorName: 'Nam Cao' },
    { slug: 'doi-thua', title: 'Đời thừa', authorName: 'Nam Cao' },
  ]);
  assert.deepEqual(matches.map(({ href }) => href), [
    '/books/lao-hac', '/books/doi-thua', '/authors/nam-cao',
  ]);
});
