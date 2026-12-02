import { apiFetch, type ApiSuccess } from './api-client.ts';
import { apiMutate, clearCsrfCache, fetchCsrfToken, type UserDto } from './auth-client.ts';
import type { BookLanguage, ReadingStatus } from './book-schemas.ts';

export interface BookmarkItemDto {
  bookId: string;
  bookTitle: string;
  bookSlug: string;
  authorName: string;
  language: BookLanguage;
  coverImageUrl: string | null;
  readingStatus: ReadingStatus;
  bookAvailable: boolean;
  bookmarkedAt: string;
}

export interface HistoryItemDto {
  bookId: string;
  bookTitle: string;
  bookSlug: string;
  authorName: string;
  language: BookLanguage;
  coverImageUrl: string | null;
  bookAvailable: boolean;
  lastChapterId: string | null;
  lastChapterNumber: number | null;
  lastChapterSlug: string | null;
  lastChapterTitle: string | null;
  chapterAvailable: boolean;
  lastReadAt: string;
}

export interface ResumeReadingDto {
  status: 'READY' | 'NOT_STARTED' | 'CHAPTER_UNAVAILABLE' | 'BOOK_UNAVAILABLE';
  redirectUrl: string;
  message: string | null;
  bookSlug: string | null;
  chapterSlug: string | null;
}

export async function updateReaderProfile(displayName: string): Promise<UserDto> {
  return apiMutate<UserDto>('/api/v1/account/profile', {
    method: 'PATCH',
    body: { displayName },
  });
}

export async function changeReaderPassword(
  currentPassword: string,
  newPassword: string,
): Promise<void> {
  await apiMutate<void>('/api/v1/account/password', {
    method: 'POST',
    body: { currentPassword, newPassword },
  });
  clearCsrfCache();
  await fetchCsrfToken(true).catch(() => {});
}

export async function listBookmarks(page = 1, pageSize = 12): Promise<ApiSuccess<BookmarkItemDto[]>> {
  return apiFetch<BookmarkItemDto[]>(
    `/api/v1/account/bookmarks?page=${page}&pageSize=${pageSize}`,
    { method: 'GET' },
  );
}

export async function getBookmarkStatus(bookId: string): Promise<boolean> {
  const res = await apiFetch<{ bookmarked: boolean }>(
    `/api/v1/account/bookmarks/${encodeURIComponent(bookId)}`,
    { method: 'GET' },
  );
  return res.data.bookmarked;
}

export async function addBookmark(bookId: string): Promise<BookmarkItemDto> {
  return apiMutate<BookmarkItemDto>('/api/v1/account/bookmarks', {
    method: 'POST',
    body: { bookId },
  });
}

export async function removeBookmark(bookId: string): Promise<void> {
  await apiMutate<void>(`/api/v1/account/bookmarks/${encodeURIComponent(bookId)}`, {
    method: 'DELETE',
  });
}

export async function listHistory(page = 1, pageSize = 12): Promise<ApiSuccess<HistoryItemDto[]>> {
  return apiFetch<HistoryItemDto[]>(
    `/api/v1/account/history?page=${page}&pageSize=${pageSize}`,
    { method: 'GET' },
  );
}

export async function upsertHistory(bookId: string, chapterId: string): Promise<HistoryItemDto> {
  return apiMutate<HistoryItemDto>(`/api/v1/account/history/${encodeURIComponent(bookId)}`, {
    method: 'PUT',
    body: { chapterId },
  });
}

export async function deleteHistory(bookId: string): Promise<void> {
  await apiMutate<void>(`/api/v1/account/history/${encodeURIComponent(bookId)}`, {
    method: 'DELETE',
  });
}

export async function resolveResumeReading(bookId: string): Promise<ResumeReadingDto> {
  const res = await apiFetch<ResumeReadingDto>(
    `/api/v1/account/history/${encodeURIComponent(bookId)}/resume`,
    { method: 'GET' },
  );
  return res.data;
}
