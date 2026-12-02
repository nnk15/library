import { apiFetch, type ApiSuccess } from './api-client.ts';
import { apiMutate } from './auth-client.ts';
import type {
  BookFormValues,
  BookLanguage,
  BookPatchPayload,
  CoverSource,
  PublishStatus,
  ReadingStatus,
} from './book-schemas.ts';

export interface BookCategoryRefDto {
  id: string;
  name: string;
  slug: string;
}

export interface AdminBookSummaryDto {
  id: string;
  title: string;
  slug: string;
  authorName: string;
  language: BookLanguage;
  coverImageUrl: string | null;
  coverSource: CoverSource;
  readingStatus: ReadingStatus;
  publishStatus: PublishStatus;
  featured: boolean;
  categories: BookCategoryRefDto[];
  totalChapterCount: number;
  publishedChapterCount: number;
  latestChapterAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AdminBookDetailDto extends AdminBookSummaryDto {
  description: string;
  sourceNote: string | null;
  licenseInfo: string | null;
}

export interface AdminBookListParams {
  q?: string;
  category?: string;
  publishStatus?: PublishStatus | '';
  readingStatus?: ReadingStatus | '';
  featured?: boolean | null;
  page?: number;
  pageSize?: number;
}

export async function listAdminBooks(
  params: AdminBookListParams = {},
): Promise<ApiSuccess<AdminBookSummaryDto[]>> {
  const qs = new URLSearchParams();
  if (params.q && params.q.trim()) qs.set('q', params.q.trim());
  if (params.category && params.category.trim()) qs.set('category', params.category.trim());
  if (params.publishStatus) qs.set('publishStatus', params.publishStatus);
  if (params.readingStatus) qs.set('readingStatus', params.readingStatus);
  if (typeof params.featured === 'boolean') qs.set('featured', String(params.featured));
  qs.set('page', String(params.page ?? 1));
  qs.set('pageSize', String(params.pageSize ?? 12));

  return apiFetch<AdminBookSummaryDto[]>(`/api/v1/admin/books?${qs.toString()}`, {
    method: 'GET',
  });
}

export async function getAdminBook(id: string): Promise<AdminBookDetailDto> {
  const res = await apiFetch<AdminBookDetailDto>(
    `/api/v1/admin/books/${encodeURIComponent(id)}`,
    { method: 'GET' },
  );
  return res.data;
}

export async function createAdminBook(
  payload: BookFormValues & { coverImageUrl?: string },
): Promise<AdminBookDetailDto> {
  return apiMutate<AdminBookDetailDto>('/api/v1/admin/books', {
    method: 'POST',
    body: {
      title: payload.title,
      slug: payload.slug || undefined,
      authorName: payload.authorName || undefined,
      language: payload.language,
      description: payload.description,
      categoryIds: payload.categoryIds,
      readingStatus: payload.readingStatus,
      featured: payload.featured,
      sourceNote: payload.sourceNote || undefined,
      licenseInfo: payload.licenseInfo || undefined,
      coverImageUrl: payload.coverImageUrl || undefined,
    },
  });
}

export async function updateAdminBook(
  id: string,
  payload: BookPatchPayload,
): Promise<AdminBookDetailDto> {
  return apiMutate<AdminBookDetailDto>(`/api/v1/admin/books/${encodeURIComponent(id)}`, {
    method: 'PATCH',
    body: payload,
  });
}

export async function updateAdminBookStatus(
  id: string,
  publishStatus: PublishStatus,
): Promise<AdminBookDetailDto> {
  return apiMutate<AdminBookDetailDto>(
    `/api/v1/admin/books/${encodeURIComponent(id)}/status`,
    {
      method: 'PATCH',
      body: { publishStatus },
    },
  );
}

export async function deleteAdminBook(id: string): Promise<void> {
  await apiMutate<void>(`/api/v1/admin/books/${encodeURIComponent(id)}`, {
    method: 'DELETE',
  });
}

export async function uploadAdminBookCover(
  id: string,
  file: File,
): Promise<AdminBookDetailDto> {
  const form = new FormData();
  form.append('file', file);
  return apiMutate<AdminBookDetailDto>(
    `/api/v1/admin/books/${encodeURIComponent(id)}/cover`,
    {
      method: 'PUT',
      body: form,
    },
  );
}

export async function setAdminBookCoverUrl(
  id: string,
  coverImageUrl: string,
): Promise<AdminBookDetailDto> {
  return apiMutate<AdminBookDetailDto>(
    `/api/v1/admin/books/${encodeURIComponent(id)}/cover`,
    {
      method: 'PUT',
      body: { coverImageUrl },
    },
  );
}

export async function deleteAdminBookCover(id: string): Promise<void> {
  await apiMutate<void>(`/api/v1/admin/books/${encodeURIComponent(id)}/cover`, {
    method: 'DELETE',
  });
}
