import { apiFetch, type ApiSuccess } from './api-client.ts';
import { apiMutate, clearCsrfCache, fetchCsrfToken, type UserDto } from './auth-client.ts';

export interface AdminDashboardDto {
  totalBooks: number;
  publishedBooks: number;
  draftBooks: number;
  hiddenBooks: number;
  totalCategories: number;
  totalChapters: number;
  publishedChapters: number;
  totalReaders: number;
  activeReaders: number;
  lockedReaders: number;
}

export interface AdminReaderDto {
  id: string;
  email: string;
  displayName: string;
  status: 'active' | 'locked';
  createdAt: string;
  updatedAt: string;
}

export async function getAdminDashboard(): Promise<AdminDashboardDto> {
  const res = await apiFetch<AdminDashboardDto>('/api/v1/admin/dashboard', { method: 'GET' });
  return res.data;
}

export async function listAdminReaders(params: {
  q?: string;
  status?: 'active' | 'locked' | '';
  page?: number;
  pageSize?: number;
} = {}): Promise<ApiSuccess<AdminReaderDto[]>> {
  const qs = new URLSearchParams();
  if (params.q?.trim()) qs.set('q', params.q.trim());
  if (params.status) qs.set('status', params.status);
  qs.set('page', String(params.page ?? 1));
  qs.set('pageSize', String(params.pageSize ?? 12));
  return apiFetch<AdminReaderDto[]>(`/api/v1/admin/users?${qs.toString()}`, { method: 'GET' });
}

export async function updateAdminReaderStatus(
  id: string,
  status: 'active' | 'locked',
): Promise<AdminReaderDto> {
  return apiMutate<AdminReaderDto>(`/api/v1/admin/users/${encodeURIComponent(id)}/status`, {
    method: 'PATCH',
    body: { status },
  });
}

export async function updateAdminProfile(displayName: string): Promise<UserDto> {
  return apiMutate<UserDto>('/api/v1/admin/profile', {
    method: 'PATCH',
    body: { displayName },
  });
}

export async function changeAdminPassword(
  currentPassword: string,
  newPassword: string,
): Promise<void> {
  await apiMutate<void>('/api/v1/admin/password', {
    method: 'POST',
    body: { currentPassword, newPassword },
  });
  clearCsrfCache();
  await fetchCsrfToken(true).catch(() => {});
}
