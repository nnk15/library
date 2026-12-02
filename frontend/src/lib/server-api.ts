import type { ApiErrorPayload, ApiSuccess, PaginationMeta } from './api-client';

export type ServerFetchResult<T> =
  | { ok: true; status: number; data: T; pagination?: PaginationMeta }
  | { ok: false; status: number; code: string; message: string };

/**
 * Server-side fetch directly to BACKEND_URL for Next.js App Router SSR pages.
 * Always uses `cache: 'no-store'` so publish/hide changes take effect immediately
 * and pages can call `notFound()` BEFORE streaming to return real HTTP 404.
 */
export async function fetchBackendServer<T>(
  path: string,
  timeoutMs = 15_000,
): Promise<ServerFetchResult<T>> {
  const backendUrl = process.env.BACKEND_URL?.replace(/\/+$/, '');
  if (!backendUrl) {
    return {
      ok: false,
      status: 503,
      code: 'SERVICE_UNAVAILABLE',
      message: 'Máy chủ Backend chưa được cấu hình (BACKEND_URL).',
    };
  }

  const normalizedPath = path.startsWith('/api/v1/')
    ? path
    : `/api/v1/${path.replace(/^\/+/, '')}`;

  try {
    const res = await fetch(`${backendUrl}${normalizedPath}`, {
      method: 'GET',
      headers: { Accept: 'application/json' },
      cache: 'no-store',
      signal: AbortSignal.timeout(timeoutMs),
    });

    const json: unknown = await res.json().catch(() => null);
    if (!res.ok) {
      const err =
        json && typeof json === 'object' && 'error' in json
          ? (json as ApiErrorPayload).error
          : null;
      return {
        ok: false,
        status: res.status,
        code: err?.code ?? 'INTERNAL_ERROR',
        message: err?.message ?? 'Không thể tải dữ liệu từ máy chủ.',
      };
    }

    if (!json || typeof json !== 'object' || !('data' in json)) {
      return {
        ok: false,
        status: 502,
        code: 'INVALID_RESPONSE',
        message: 'Phản hồi từ máy chủ không hợp lệ.',
      };
    }

    const payload = json as ApiSuccess<T>;
    return {
      ok: true,
      status: res.status,
      data: payload.data,
      pagination: payload.pagination,
    };
  } catch {
    return {
      ok: false,
      status: 503,
      code: 'SERVICE_UNAVAILABLE',
      message: 'Không thể kết nối tới máy chủ Backend. Vui lòng thử lại.',
    };
  }
}
