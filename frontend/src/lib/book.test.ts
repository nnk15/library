import assert from 'node:assert/strict';
import test from 'node:test';
import {
  bookFormSchema,
  buildBookPatchPayload,
  MAX_COVER_FILE_BYTES,
  resolvePostStatusChangeAction,
  slugifyBookTitle,
  validateCoverFileMeta,
  validateCoverUrl,
} from './book-schemas.ts';

const CAT_A = '11111111-1111-4111-8111-111111111111';
const CAT_B = '22222222-2222-4222-8222-222222222222';

test('slugifyBookTitle handles Vietnamese diacritics and English titles cleanly', () => {
  assert.equal(slugifyBookTitle('Dế Mèn Phiêu Lưu Ký'), 'de-men-phieu-luu-ky');
  assert.equal(slugifyBookTitle('Pride and Prejudice'), 'pride-and-prejudice');
  assert.equal(slugifyBookTitle('Đất Rừng Phương Nam!'), 'dat-rung-phuong-nam');
});

test('bookFormSchema normalizes NFD Vietnamese text before enforcing 255-char title limit', () => {
  const nfc255 = 'ệ'.repeat(255);
  const nfd255 = nfc255.normalize('NFD');
  assert.ok(nfd255.length > 255);

  const ok = bookFormSchema.safeParse({
    title: nfd255,
    slug: '',
    authorName: '',
    language: 'vi',
    description: 'Mô tả hợp lệ',
    categoryIds: [CAT_A],
    readingStatus: 'ongoing',
    featured: false,
    sourceNote: '',
    licenseInfo: '',
  });
  assert.equal(ok.success, true);
  if (ok.success) {
    assert.equal(ok.data.title.length, 255);
  }

  const noCat = bookFormSchema.safeParse({
    title: 'Sách thiếu thể loại',
    language: 'vi',
    description: 'Mô tả',
    categoryIds: [],
    readingStatus: 'ongoing',
    featured: false,
  });
  assert.equal(noCat.success, false);
});

test('buildBookPatchPayload emits only changed fields to prevent two-tab overwrites', () => {
  const initial = {
    title: 'Truyện Kiều',
    slug: 'truyen-kieu',
    authorName: 'Nguyễn Du',
    language: 'vi' as const,
    description: 'Mô tả gốc',
    categoryIds: [CAT_A, CAT_B],
    readingStatus: 'completed' as const,
    featured: true,
    sourceNote: 'Bản miền công cộng',
    licenseInfo: 'Public Domain',
  };

  // Identical form (with reordered categoryIds) emits empty patch
  const parsedSame = bookFormSchema.parse({
    ...initial,
    categoryIds: [CAT_B, CAT_A],
  });
  assert.deepEqual(buildBookPatchPayload(initial, parsedSame), {});

  // Changing only title omits description, sourceNote, categories, slug
  const parsedTitleOnly = bookFormSchema.parse({
    ...initial,
    title: 'Đoạn Trường Tân Thanh',
  });
  assert.deepEqual(buildBookPatchPayload(initial, parsedTitleOnly), {
    title: 'Đoạn Trường Tân Thanh',
  });

  // Clearing sourceNote explicitly emits null; clearing author resets to "" (Backend maps to Khuyết danh)
  const parsedClear = bookFormSchema.parse({
    ...initial,
    authorName: '',
    sourceNote: '',
  });
  assert.deepEqual(buildBookPatchPayload(initial, parsedClear), {
    authorName: '',
    sourceNote: null,
  });
});

test('validateCoverUrl enforces strict HTTPS-only rules (EX-19)', () => {
  assert.deepEqual(validateCoverUrl('https://images.example.com/covers/a.jpg'), {
    ok: true,
    url: 'https://images.example.com/covers/a.jpg',
  });
  assert.deepEqual(validateCoverUrl('HTTPS://cdn.example.org/p.png?w=600'), {
    ok: true,
    url: 'https://cdn.example.org/p.png?w=600',
  });

  assert.equal(validateCoverUrl('http://example.com/cover.jpg').ok, false);
  assert.equal(validateCoverUrl('javascript:alert(1)').ok, false);
  assert.equal(validateCoverUrl('data:image/png;base64,AAA=').ok, false);
  assert.equal(validateCoverUrl('https://user:pass@example.com/a.jpg').ok, false);
  assert.equal(validateCoverUrl('https://localhost/a.jpg').ok, false);
  assert.equal(validateCoverUrl('https://example.com/has space.jpg').ok, false);
});

test('validateCoverFileMeta rejects oversized files and non-image formats (EX-17)', () => {
  assert.equal(
    validateCoverFileMeta({ name: 'cover.webp', size: 120_000, type: 'image/webp' }).ok,
    true,
  );
  assert.equal(
    validateCoverFileMeta({ name: 'big.jpg', size: MAX_COVER_FILE_BYTES + 1, type: 'image/jpeg' }).ok,
    false,
  );
  assert.equal(
    validateCoverFileMeta({ name: 'vector.svg', size: 512, type: 'image/svg+xml' }).ok,
    false,
  );
  assert.equal(
    validateCoverFileMeta({ name: 'empty.png', size: 0, type: 'image/png' }).ok,
    false,
  );
});

test('resolvePostStatusChangeAction reloads filtered list and steps back from empty page > 1', () => {
  // Hiding the only item on page 2 while filtering published -> jump to page 1
  assert.equal(resolvePostStatusChangeAction('published', 'hidden', 1, 2), 'prev-page');
  // Hiding one of multiple items on page 2 while filtering published -> reload page 2
  assert.equal(resolvePostStatusChangeAction('published', 'hidden', 4, 2), 'reload');
  // Hiding the only item on page 1 while filtering published -> reload page 1 (shows empty state)
  assert.equal(resolvePostStatusChangeAction('published', 'hidden', 1, 1), 'reload');
  // Unfiltered list -> reload current page to keep ordering & totals fresh
  assert.equal(resolvePostStatusChangeAction('', 'hidden', 1, 2), 'reload');
});
