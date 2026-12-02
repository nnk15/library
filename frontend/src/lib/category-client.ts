import { apiFetch } from './api-client.ts';
import { apiMutate } from './auth-client.ts';
import type { CategoryFormValues } from './category-schemas.ts';

export interface PublicCategoryDto {
  id: string;
  name: string;
  slug: string;
  description: string | null;
  publishedBookCount: number;
}

export interface AdminCategoryDto {
  id: string;
  name: string;
  slug: string;
  description: string | null;
  bookCount: number;
  createdAt: string;
  updatedAt: string;
}

export async function listPublicCategories(): Promise<PublicCategoryDto[]> {
  const res = await apiFetch<PublicCategoryDto[]>('/api/v1/categories', { method: 'GET' });
  return res.data;
}

export async function listAdminCategories(): Promise<AdminCategoryDto[]> {
  const res = await apiFetch<AdminCategoryDto[]>('/api/v1/admin/categories', { method: 'GET' });
  return res.data;
}

export async function getAdminCategory(id: string): Promise<AdminCategoryDto> {
  const res = await apiFetch<AdminCategoryDto>(`/api/v1/admin/categories/${encodeURIComponent(id)}`, {
    method: 'GET',
  });
  return res.data;
}

export async function createAdminCategory(payload: CategoryFormValues): Promise<AdminCategoryDto> {
  return apiMutate<AdminCategoryDto>('/api/v1/admin/categories', {
    method: 'POST',
    body: {
      name: payload.name,
      slug: payload.slug || undefined,
      description: payload.description || undefined,
    },
  });
}

export async function updateAdminCategory(
  id: string,
  payload: CategoryFormValues,
): Promise<AdminCategoryDto> {
  return apiMutate<AdminCategoryDto>(`/api/v1/admin/categories/${encodeURIComponent(id)}`, {
    method: 'PATCH',
    body: {
      name: payload.name,
      slug: payload.slug || undefined,
      description: payload.description,
    },
  });
}

export async function deleteAdminCategory(id: string): Promise<void> {
  await apiMutate<void>(`/api/v1/admin/categories/${encodeURIComponent(id)}`, {
    method: 'DELETE',
  });
}
