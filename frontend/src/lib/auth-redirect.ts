export type UserRole = 'reader' | 'admin';

const READER_ALLOWED_PREFIXES = [
  '/books',
  '/account/profile',
  '/account/password',
  '/account/bookshelf',
  '/account/history',
  '/account/notes',
  '/account/insights',
  '/about',
  '/terms',
  '/privacy',
  '/credits',
];

const AUTH_LOOP_PATHS = new Set(['/login', '/register', '/admin/login']);

/**
 * Validates the `next` post-login redirect parameter against Open Redirect attacks
 * and enforces role-based route allowlists (UF-05, UF-12, Architecture v1.3 §5.1).
 */
export function safeNextPath(
  rawNext: string | null | undefined,
  role: UserRole,
): string {
  const fallback = role === 'admin' ? '/admin' : '/';
  if (typeof rawNext !== 'string') {
    return fallback;
  }

  const trimmed = rawNext.trim();
  if (!trimmed) {
    return fallback;
  }

  // Reject control chars, backslashes, or protocol-relative prefixes
  if (
    /[\u0000-\u001F\u007F\\]/.test(trimmed) ||
    !trimmed.startsWith('/') ||
    trimmed.startsWith('//')
  ) {
    return fallback;
  }

  let parsed: URL;
  try {
    parsed = new URL(trimmed, 'http://library.local');
  } catch {
    return fallback;
  }

  if (parsed.origin !== 'http://library.local') {
    return fallback;
  }

  const pathname = parsed.pathname;
  if (!pathname.startsWith('/') || pathname.startsWith('//') || AUTH_LOOP_PATHS.has(pathname)) {
    return fallback;
  }

  const normalizedTarget = `${pathname}${parsed.search}${parsed.hash}`;

  if (role === 'admin') {
    // Admin ignores /account/* and non-admin paths, allowing only /admin or /admin/*
    if (pathname === '/admin' || pathname.startsWith('/admin/')) {
      return normalizedTarget;
    }
    return fallback;
  }

  // Reader allowlist: home, public reading/system pages, and /account/* routes
  if (pathname === '/') {
    return normalizedTarget;
  }

  const allowed = READER_ALLOWED_PREFIXES.some(
    (prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`),
  );
  return allowed ? normalizedTarget : fallback;
}
