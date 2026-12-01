export interface PaginationMeta {
  page: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
  hasNextPage: boolean;
  hasPreviousPage: boolean;
}

export interface ApiSuccess<T> {
  data: T;
  pagination?: PaginationMeta;
}

export interface ApiErrorPayload {
  error: {
    code: string;
    message: string;
    fields?: Record<string, string[]>;
    requestId?: string;
  };
}

export class ApiClientError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string,
    public readonly fields?: Record<string, string[]>,
  ) {
    super(message);
    this.name = 'ApiClientError';
  }
}

export async function apiFetch<T>(
  path: string,
  init: RequestInit = {},
): Promise<ApiSuccess<T>> {
  const url = path.startsWith('/api/v1/') ? path : `/api/v1/${path.replace(/^\/+/, '')}`;
  const res = await fetch(url, {
    credentials: 'same-origin',
    cache: 'no-store',
    ...init,
  });

  if (res.status === 204) {
    return { data: undefined as T };
  }

  const json = await res.json().catch(() => null);
  if (!res.ok) {
    const err = (json as ApiErrorPayload | null)?.error;
    throw new ApiClientError(
      res.status,
      err?.code ?? 'INTERNAL_ERROR',
      err?.message ?? 'Đã xảy ra lỗi hệ thống. Vui lòng thử lại sau.',
      err?.fields,
    );
  }
  return json as ApiSuccess<T>;
}
