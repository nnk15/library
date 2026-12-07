import assert from 'node:assert/strict';
import test from 'node:test';
import {
  buildAuthorDirectory,
  findCuratedAuthorBySlug,
  getAllCuratedAuthors,
  getAuthorInitials,
  resolveAuthorPageData,
  selectSpotlightAuthors,
  slugifyAuthorName,
} from './authors.ts';
import type { PublicBookSummaryDto } from './public-types.ts';

function makeBook(overrides: Partial<PublicBookSummaryDto>): PublicBookSummaryDto {
  return {
    id: overrides.id ?? 'id-1',
    title: overrides.title ?? 'Lão Hạc',
    slug: overrides.slug ?? 'lao-hac',
    authorName: overrides.authorName ?? 'Nam Cao',
    language: overrides.language ?? 'vi',
    coverImageUrl: overrides.coverImageUrl ?? null,
    readingStatus: overrides.readingStatus ?? 'completed',
    featured: overrides.featured ?? false,
    publishedChapterCount: overrides.publishedChapterCount ?? 1,
    latestChapterAt: overrides.latestChapterAt ?? null,
    categories: overrides.categories ?? [],
  };
}

test('slugifyAuthorName normalizes Vietnamese and accented European author names consistently', () => {
  assert.equal(slugifyAuthorName('Nam Cao'), 'nam-cao');
  assert.equal(slugifyAuthorName('Thạch Lam'), 'thach-lam');
  assert.equal(slugifyAuthorName('Ngô Tất Tố'), 'ngo-tat-to');
  assert.equal(slugifyAuthorName('Tản Đà'), 'tan-da');
  assert.equal(slugifyAuthorName('Charlotte Brontë'), 'charlotte-bronte');
  assert.equal(slugifyAuthorName('F. Scott Fitzgerald'), 'f-scott-fitzgerald');
  assert.equal(slugifyAuthorName('   '), 'khuyet-danh');
});

test('getAuthorInitials extracts readable 1-2 character monograms', () => {
  assert.equal(getAuthorInitials('Nam Cao'), 'NC');
  assert.equal(getAuthorInitials('Arthur Conan Doyle'), 'AD');
  assert.equal(getAuthorInitials('Saki'), 'SA');
  assert.equal(getAuthorInitials(''), '?');
});

test('all 80 curated author profiles have unique slugs, non-empty Vietnamese bios, and valid HTTPS portraits', () => {
  const curated = getAllCuratedAuthors();
  assert.equal(curated.length, 80);

  const slugs = new Set<string>();
  let withPortrait = 0;

  for (const author of curated) {
    assert.ok(author.slug.length > 0);
    assert.equal(author.slug, slugifyAuthorName(author.name));
    assert.equal(slugs.has(author.slug), false, `Duplicate author slug: ${author.slug}`);
    slugs.add(author.slug);

    assert.ok(author.bio.trim().length >= 120, `Bio too short for ${author.name}`);
    assert.ok(author.lifespan.trim().length > 0);
    assert.ok(author.nationality.trim().length > 0);
    assert.ok(author.notableWorks.length >= 1);

    if (author.portraitUrl !== null) {
      assert.ok(
        author.portraitUrl.startsWith('https://'),
        `Portrait URL must be HTTPS for ${author.name}: ${author.portraitUrl}`,
      );
      withPortrait += 1;
    }
  }

  assert.ok(withPortrait >= 75, `Expected >= 75 portraits, got ${withPortrait}`);
  assert.ok(findCuratedAuthorBySlug('nam-cao')?.portraitUrl?.startsWith('https://'));
  assert.ok(findCuratedAuthorBySlug('thach-lam')?.portraitUrl?.startsWith('https://'));
  assert.ok(findCuratedAuthorBySlug('ho-bieu-chanh')?.portraitUrl?.startsWith('https://'));
  assert.ok(findCuratedAuthorBySlug('nguyen-du')?.portraitUrl?.startsWith('https://'));
});

test('buildAuthorDirectory groups books accurately and places Vietnamese authors first', () => {
  const books = [
    makeBook({ id: '1', title: 'Pride and Prejudice', slug: 'pride', authorName: 'Jane Austen', language: 'en', publishedChapterCount: 62 }),
    makeBook({ id: '2', title: 'Emma', slug: 'emma', authorName: 'Jane Austen', language: 'en', publishedChapterCount: 55 }),
    makeBook({ id: '3', title: 'Lão Hạc', slug: 'lao-hac', authorName: 'Nam Cao', language: 'vi', publishedChapterCount: 1 }),
    makeBook({ id: '4', title: 'Truyện mới', slug: 'truyen-moi', authorName: 'Tác Giả Mới', language: 'vi', publishedChapterCount: 3 }),
  ];

  const dir = buildAuthorDirectory(books);
  assert.equal(dir.length, 3);
  assert.equal(dir[0]?.slug, 'nam-cao');
  assert.equal(dir[0]?.bookCount, 1);
  assert.equal(dir[1]?.slug, 'tac-gia-moi');
  assert.equal(dir[1]?.totalChapterCount, 3);
  assert.equal(dir[2]?.slug, 'jane-austen');
  assert.equal(dir[2]?.bookCount, 2);
  assert.equal(dir[2]?.totalChapterCount, 117);
});

test('resolveAuthorPageData matches exact author slug, supports dynamic unknown authors, and returns null for unknown slugs', () => {
  const books = [
    makeBook({ id: '1', title: 'Lão Hạc', slug: 'lao-hac', authorName: 'Nam Cao', publishedChapterCount: 1 }),
    makeBook({ id: '2', title: 'Đời thừa', slug: 'doi-thua', authorName: 'Nam Cao', publishedChapterCount: 1 }),
    makeBook({ id: '3', title: 'Tác phẩm mới', slug: 'tac-pham-moi', authorName: 'Nguyễn Văn A', publishedChapterCount: 4 }),
  ];

  const namCao = resolveAuthorPageData('nam-cao', books);
  assert.ok(namCao);
  assert.equal(namCao.profile.name, 'Nam Cao');
  assert.equal(namCao.books.length, 2);
  assert.equal(namCao.totalChapterCount, 2);

  const dynamicAuthor = resolveAuthorPageData('nguyen-van-a', books);
  assert.ok(dynamicAuthor);
  assert.equal(dynamicAuthor.profile.name, 'Nguyễn Văn A');
  assert.equal(dynamicAuthor.books.length, 1);
  assert.equal(dynamicAuthor.profile.portraitUrl, null);

  assert.equal(resolveAuthorPageData('non-existent-author-xyz', books), null);
});

test('selectSpotlightAuthors backfills up to 6 diverse curated authors even when sample books share one author', () => {
  const singleAuthorSample = [
    makeBook({ id: '1', title: 'Sống mòn', slug: 'song-mon', authorName: 'Nam Cao', language: 'vi', publishedChapterCount: 19 }),
    makeBook({ id: '2', title: 'Đôi mắt', slug: 'doi-mat', authorName: 'Nam Cao', language: 'vi', publishedChapterCount: 1 }),
  ];

  const spotlight = selectSpotlightAuthors(singleAuthorSample, 6);
  assert.equal(spotlight.length, 6);
  assert.equal(spotlight[0]?.slug, 'nam-cao');
  assert.equal(new Set(spotlight.map((a) => a.slug)).size, 6);
  assert.equal(selectSpotlightAuthors([], 6).length, 0);
});
