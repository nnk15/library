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
  readonly status: number;
  readonly code: string;
  readonly fields?: Record<string, string[]>;

  constructor(
    status: number,
    code: string,
    message: string,
    fields?: Record<string, string[]>,
  ) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.code = code;
    this.fields = fields;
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

  const json: unknown = await res.json().catch(() => null);
  if (!res.ok) {
    const err =
      json && typeof json === 'object' && 'error' in json
        ? (json as ApiErrorPayload).error
        : null;
    throw new ApiClientError(
      res.status,
      err?.code ?? 'INTERNAL_ERROR',
      err?.message ?? 'Đã xảy ra lỗi hệ thống. Vui lòng thử lại sau.',
      err?.fields,
    );
  }

  if (!json || typeof json !== 'object' || !('data' in json)) {
    throw new ApiClientError(
      res.status,
      'INVALID_RESPONSE',
      'Phản hồi từ máy chủ không đúng định dạng JSON hợp lệ.',
    );
  }

  return json as ApiSuccess<T>;
}
