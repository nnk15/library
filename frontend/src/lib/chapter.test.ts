import assert from 'node:assert/strict';
import test from 'node:test';
import {
  buildChapterPatchPayload,
  chapterFormSchema,
  MAX_CHAPTER_CONTENT_BYTES,
  normalizePlainText,
  slugifyChapterTitle,
  utf8ByteLength,
} from './chapter-schemas.ts';

test('normalizePlainText converts CRLF to LF and normalizes Unicode NFC', () => {
  const nfd = 'Chương 1\r\n\r\nTiếng Việt'.normalize('NFD');
  const norm = normalizePlainText(nfd);
  assert.equal(norm, 'Chương 1\n\nTiếng Việt');
  assert.equal(slugifyChapterTitle('Chương 1: Khởi đầu!'), 'chuong-1-khoi-dau');
});

test('chapterFormSchema enforces 512 KiB UTF-8 byte ceiling and positive chapterNumber', () => {
  const tooBig = 'a'.repeat(MAX_CHAPTER_CONTENT_BYTES + 1);
  assert.equal(
    chapterFormSchema.safeParse({
      chapterNumber: 1,
      title: 'Chương 1',
      chapterSlug: '',
      content: tooBig,
    }).success,
    false,
  );
  assert.equal(
    chapterFormSchema.safeParse({
      chapterNumber: 0,
      title: 'Chương 0',
      chapterSlug: '',
      content: 'abc',
    }).success,
    false,
  );
  assert.ok(utf8ByteLength('Tiếng Việt') > 'Tiếng Việt'.length);
});

test('buildChapterPatchPayload emits only modified fields', () => {
  const initial = { chapterNumber: 1, title: 'Chương 1', content: 'Nội dung gốc' };
  const parsed = chapterFormSchema.parse({
    chapterNumber: 1,
    title: 'Chương 1',
    chapterSlug: '',
    content: 'Nội dung sửa\r\nmới',
  });
  assert.deepEqual(buildChapterPatchPayload(initial, parsed), {
    content: 'Nội dung sửa\nmới',
  });
});
