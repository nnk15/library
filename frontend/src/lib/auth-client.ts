import { ApiClientError, apiFetch } from './api-client.ts';
import type { UserRole } from './auth-redirect.ts';

export interface UserDto {
  id: string;
  email: string;
  displayName: string;
  role: UserRole;
  status: 'active' | 'locked';
  createdAt: string;
  emailVerified: boolean;
  googleLinked: boolean;
}

export interface AuthOptions {
  emailEnabled: boolean;
  googleEnabled: boolean;
}

export interface CsrfTokenDto {
  token: string;
  headerName: string;
  parameterName: string;
}

export type SessionStatus = 'authenticated' | 'guest' | 'locked' | 'unavailable';

export interface SessionState {
  status: SessionStatus;
  user: UserDto | null;
  lockedNotice: string | null;
  errorMessage: string | null;
}

let cachedCsrf: CsrfTokenDto | null = null;

export function clearCsrfCache(): void {
  cachedCsrf = null;
}

export async function fetchCsrfToken(forceRefresh = false): Promise<CsrfTokenDto> {
  if (cachedCsrf && !forceRefresh) {
    return cachedCsrf;
  }
  const res = await apiFetch<CsrfTokenDto>('/api/v1/auth/csrf', { method: 'GET' });
  cachedCsrf = res.data;
  return res.data;
}

export async function apiMutate<T>(
  path: string,
  options: {
    method?: 'POST' | 'PUT' | 'PATCH' | 'DELETE';
    body?: unknown;
  } = {},
): Promise<T> {
  const method = options.method ?? 'POST';
  const send = async (csrf: CsrfTokenDto) => {
    const headers: Record<string, string> = {
      [csrf.headerName]: csrf.token,
    };
    let serializedBody: BodyInit | undefined;
    if (options.body !== undefined) {
      if (options.body instanceof FormData) {
        serializedBody = options.body;
      } else {
        headers['Content-Type'] = 'application/json';
        serializedBody = JSON.stringify(options.body);
      }
    }
    const res = await apiFetch<T>(path, {
      method,
      headers,
      body: serializedBody,
    });
    return res.data;
  };

  const csrf = await fetchCsrfToken(false);
  try {
    return await send(csrf);
  } catch (err) {
    if (err instanceof ApiClientError && err.status === 403 && err.code === 'CSRF_INVALID') {
      const refreshed = await fetchCsrfToken(true);
      return await send(refreshed);
    }
    throw err;
  }
}

export async function getSessionState(): Promise<SessionState> {
  try {
    const res = await apiFetch<UserDto>('/api/v1/auth/me', { method: 'GET' });
    return { status: 'authenticated', user: res.data, lockedNotice: null, errorMessage: null };
  } catch (err) {
    if (err instanceof ApiClientError) {
      if (err.status === 401) {
        return { status: 'guest', user: null, lockedNotice: null, errorMessage: null };
      }
      if (err.status === 403 && err.code === 'ACCOUNT_LOCKED') {
        clearCsrfCache();
        return { status: 'locked', user: null, lockedNotice: err.message, errorMessage: null };
      }
      return {
        status: 'unavailable',
        user: null,
        lockedNotice: null,
        errorMessage: err.message || 'Không thể kiểm tra trạng thái phiên lúc này.',
      };
    }
    return {
      status: 'unavailable',
      user: null,
      lockedNotice: null,
      errorMessage: 'Không thể kết nối tới máy chủ để kiểm tra phiên đăng nhập.',
    };
  }
}

export async function registerUser(payload: {
  displayName: string;
  email: string;
  password: string;
}): Promise<UserDto | { emailVerificationRequired: true }> {
  return apiMutate<UserDto | { emailVerificationRequired: true }>('/api/v1/auth/register', {
    method: 'POST',
    body: payload,
  });
}

export async function getAuthOptions(): Promise<AuthOptions> {
  const result = await apiFetch<AuthOptions>('/api/v1/auth/options');
  return result.data;
}

export async function sendAccountEmail(action: 'resend-verification' | 'forgot-password', email: string): Promise<void> {
  await apiMutate(`/api/v1/auth/${action}`, { body: { email } });
}

export async function verifyEmail(token: string): Promise<void> {
  await apiMutate('/api/v1/auth/verify-email', { body: { token } });
}

export async function resetPassword(token: string, password: string): Promise<void> {
  await apiMutate('/api/v1/auth/reset-password', { body: { token, password } });
  clearCsrfCache();
}

export async function startGoogle(mode: 'login' | 'link', next?: string): Promise<void> {
  const data = await apiMutate<{ authorizationUrl: string }>('/api/v1/auth/google/start', { body: { mode, next } });
  const authorization = new URL(data.authorizationUrl);
  if (authorization.origin !== 'https://accounts.google.com' || authorization.pathname !== '/o/oauth2/v2/auth') {
    throw new Error('Đường dẫn xác thực Google không hợp lệ.');
  }
  window.location.assign(authorization.href);
}

export async function loginUser(
  payload: { email: string; password: string },
  adminOnly = false,
): Promise<UserDto> {
  const endpoint = adminOnly ? '/api/v1/auth/admin/login' : '/api/v1/auth/login';
  const user = await apiMutate<UserDto>(endpoint, {
    method: 'POST',
    body: payload,
  });
  // Session ID & CSRF token rotated on login (Architecture v1.3 §5.1 step 4)
  clearCsrfCache();
  await fetchCsrfToken(true).catch(() => {});
  return user;
}

export async function logoutUser(): Promise<void> {
  await apiMutate<void>('/api/v1/auth/logout', { method: 'POST' });
  clearCsrfCache();
  await fetchCsrfToken(true).catch(() => {});
}

export function formatLogoutError(err: unknown): string {
  if (err instanceof ApiClientError && err.message) {
    return `${err.message} Vui lòng thử đăng xuất lại.`;
  }
  return 'Không thể đăng xuất do lỗi kết nối tới máy chủ. Phiên hiện tại chưa bị hủy — vui lòng thử lại.';
}
