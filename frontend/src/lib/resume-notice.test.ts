import assert from 'node:assert/strict';
import test from 'node:test';
import {
  consumeResumeNotice,
  planResumeNavigation,
  saveResumeNotice,
  type StorageLike,
} from './resume-notice.ts';

function createMemoryStorage(): StorageLike {
  const map = new Map<string, string>();
  return {
    getItem: (key) => map.get(key) ?? null,
    setItem: (key, val) => {
      map.set(key, val);
    },
    removeItem: (key) => {
      map.delete(key);
    },
  };
}

const FALLBACKS = {
  chapterUnavailable: 'Chương bạn đọc gần nhất không còn khả dụng.',
  bookUnavailable: 'Cuốn sách này hiện không còn công khai.',
};

test('planResumeNavigation navigates and carries notice for BOOK_UNAVAILABLE from detail, history, and bookshelf (BR-22)', () => {
  const res = {
    status: 'BOOK_UNAVAILABLE' as const,
    redirectUrl: '/books',
    message: 'Cuốn sách này hiện không còn công khai.',
  };

  const fromDetail = planResumeNavigation(res, '/books/sach-bi-an', FALLBACKS);
  assert.deepEqual(fromDetail, {
    action: 'navigate',
    url: '/books',
    notice: 'Cuốn sách này hiện không còn công khai.',
  });

  const fromHistory = planResumeNavigation(res, '/account/history', FALLBACKS);
  assert.deepEqual(fromHistory, {
    action: 'navigate',
    url: '/books',
    notice: 'Cuốn sách này hiện không còn công khai.',
  });

  const fromBookshelf = planResumeNavigation(res, '/account/bookshelf', FALLBACKS);
  assert.deepEqual(fromBookshelf, {
    action: 'navigate',
    url: '/books',
    notice: 'Cuốn sách này hiện không còn công khai.',
  });
});

test('planResumeNavigation carries notice across navigation for CHAPTER_UNAVAILABLE and stays when already on book detail', () => {
  const res = {
    status: 'CHAPTER_UNAVAILABLE' as const,
    redirectUrl: '/books/truyen-kieu',
    message: 'Chương đã ẩn, vui lòng chọn chương khác.',
  };

  const fromHistory = planResumeNavigation(res, '/account/history', FALLBACKS);
  assert.deepEqual(fromHistory, {
    action: 'navigate',
    url: '/books/truyen-kieu',
    notice: 'Chương đã ẩn, vui lòng chọn chương khác.',
  });

  const fromBookDetail = planResumeNavigation(res, '/books/truyen-kieu', FALLBACKS);
  assert.deepEqual(fromBookDetail, {
    action: 'stay',
    notice: 'Chương đã ẩn, vui lòng chọn chương khác.',
  });
});

test('saveResumeNotice and consumeResumeNotice hand off notice exactly once on matching target route', () => {
  const storage = createMemoryStorage();
  const now = 1_700_000_000_000;

  saveResumeNotice('Chương đã bị ẩn.', '/books/truyen-kieu', storage, now);

  // Unrelated path must not consume the notice
  assert.equal(consumeResumeNotice('/account/history', storage, now + 500), null);

  // Destination path consumes the notice once
  assert.equal(consumeResumeNotice('/books/truyen-kieu', storage, now + 1000), 'Chương đã bị ẩn.');

  // Second read returns null (already consumed)
  assert.equal(consumeResumeNotice('/books/truyen-kieu', storage, now + 1500), null);

  // Expired notices (> 60s) are discarded
  saveResumeNotice('Sách đã ẩn.', '/books', storage, now);
  assert.equal(consumeResumeNotice('/books', storage, now + 65_000), null);
});
