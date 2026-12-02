import { apiFetch } from './api-client.ts';
import { apiMutate } from './auth-client.ts';
import type { PublishStatus } from './book-schemas.ts';
import type { ChapterFormValues, ChapterPatchPayload } from './chapter-schemas.ts';

export interface AdminChapterSummaryDto {
  id: string;
  bookId: string;
  chapterNumber: number;
  chapterSlug: string;
  title: string;
  publishStatus: PublishStatus;
  firstPublishedAt: string | null;
  contentBytes: number;
  createdAt: string;
  updatedAt: string;
}

export interface AdminChapterDetailDto extends AdminChapterSummaryDto {
  content: string;
}

export interface ChapterStatusChangeDto {
  chapter: AdminChapterDetailDto;
  bookPublishStatus: PublishStatus;
  bookAutoHidden: boolean;
  bookLatestChapterAt: string | null;
}

export async function listAdminChapters(bookId: string): Promise<AdminChapterSummaryDto[]> {
  const res = await apiFetch<AdminChapterSummaryDto[]>(
    `/api/v1/admin/books/${encodeURIComponent(bookId)}/chapters`,
    { method: 'GET' },
  );
  return res.data;
}

export async function getAdminChapter(
  bookId: string,
  chapterId: string,
): Promise<AdminChapterDetailDto> {
  const res = await apiFetch<AdminChapterDetailDto>(
    `/api/v1/admin/books/${encodeURIComponent(bookId)}/chapters/${encodeURIComponent(chapterId)}`,
    { method: 'GET' },
  );
  return res.data;
}

export async function createAdminChapter(
  bookId: string,
  payload: ChapterFormValues,
): Promise<AdminChapterDetailDto> {
  return apiMutate<AdminChapterDetailDto>(
    `/api/v1/admin/books/${encodeURIComponent(bookId)}/chapters`,
    {
      method: 'POST',
      body: {
        chapterNumber: payload.chapterNumber,
        title: payload.title,
        chapterSlug: payload.chapterSlug || undefined,
        content: payload.content,
      },
    },
  );
}

export async function updateAdminChapter(
  bookId: string,
  chapterId: string,
  payload: ChapterPatchPayload,
): Promise<AdminChapterDetailDto> {
  return apiMutate<AdminChapterDetailDto>(
    `/api/v1/admin/books/${encodeURIComponent(bookId)}/chapters/${encodeURIComponent(chapterId)}`,
    {
      method: 'PATCH',
      body: payload,
    },
  );
}

export async function updateAdminChapterStatus(
  bookId: string,
  chapterId: string,
  publishStatus: PublishStatus,
): Promise<ChapterStatusChangeDto> {
  return apiMutate<ChapterStatusChangeDto>(
    `/api/v1/admin/books/${encodeURIComponent(bookId)}/chapters/${encodeURIComponent(chapterId)}/status`,
    {
      method: 'PATCH',
      body: { publishStatus },
    },
  );
}

export async function deleteAdminChapter(bookId: string, chapterId: string): Promise<void> {
  await apiMutate<void>(
    `/api/v1/admin/books/${encodeURIComponent(bookId)}/chapters/${encodeURIComponent(chapterId)}`,
    { method: 'DELETE' },
  );
}

export async function reorderAdminChapter(
  bookId: string,
  chapterId: string,
  direction: 'up' | 'down',
): Promise<AdminChapterSummaryDto[]> {
  return apiMutate<AdminChapterSummaryDto[]>(
    `/api/v1/admin/books/${encodeURIComponent(bookId)}/chapters/${encodeURIComponent(chapterId)}/reorder`,
    {
      method: 'POST',
      body: { direction },
    },
  );
}
