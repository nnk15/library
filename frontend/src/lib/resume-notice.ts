export interface ResumeLikeResponse {
  status: 'READY' | 'NOT_STARTED' | 'CHAPTER_UNAVAILABLE' | 'BOOK_UNAVAILABLE';
  redirectUrl: string;
  message: string | null;
}

export interface StorageLike {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

export interface ResumeNavigationPlan {
  action: 'navigate' | 'stay';
  url?: string;
  notice?: string;
}

interface StoredResumeNotice {
  message: string;
  targetPath: string;
  createdAt: number;
}

const STORAGE_KEY = 'library_resume_notice';
const NOTICE_TTL_MS = 60_000;

export function normalizeRoutePath(rawPath: string): string {
  const trimmed = rawPath.trim();
  if (!trimmed) return '/';
  const withoutQuery = trimmed.split('?')[0]?.split('#')[0] ?? '/';
  let decoded = withoutQuery;
  try {
    decoded = decodeURIComponent(withoutQuery);
  } catch {
    decoded = withoutQuery;
  }
  const normalized = decoded.replace(/\/+$/, '');
  return normalized.length === 0 ? '/' : normalized;
}

export function planResumeNavigation(
  res: ResumeLikeResponse,
  currentPath: string,
  fallbacks: { chapterUnavailable: string; bookUnavailable: string },
): ResumeNavigationPlan {
  const currentNorm = normalizeRoutePath(currentPath);

  if (res.status === 'READY') {
    return { action: 'navigate', url: res.redirectUrl };
  }

  if (res.status === 'NOT_STARTED') {
    const targetUrl = res.redirectUrl || '/books';
    if (normalizeRoutePath(targetUrl) === currentNorm) {
      return { action: 'stay' };
    }
    return { action: 'navigate', url: targetUrl };
  }

  if (res.status === 'CHAPTER_UNAVAILABLE') {
    const notice = res.message || fallbacks.chapterUnavailable;
    const targetUrl = res.redirectUrl || '/books';
    if (normalizeRoutePath(targetUrl) === currentNorm) {
      return { action: 'stay', notice };
    }
    return { action: 'navigate', url: targetUrl, notice };
  }

  // BOOK_UNAVAILABLE (BR-22: notify and redirect away to /books or bookshelf)
  const notice = res.message || fallbacks.bookUnavailable;
  const targetUrl = res.redirectUrl || '/books';
  if (normalizeRoutePath(targetUrl) === currentNorm) {
    return { action: 'stay', notice };
  }
  return { action: 'navigate', url: targetUrl, notice };
}

function getDefaultStorage(): StorageLike | null {
  try {
    if (typeof window !== 'undefined' && window.sessionStorage) {
      return window.sessionStorage;
    }
  } catch {
    return null;
  }
  return null;
}

export function saveResumeNotice(
  message: string,
  targetPath: string,
  storage: StorageLike | null = getDefaultStorage(),
  nowMs: number = Date.now(),
): void {
  if (!storage || !message.trim()) return;
  try {
    const payload: StoredResumeNotice = {
      message: message.trim(),
      targetPath: normalizeRoutePath(targetPath),
      createdAt: nowMs,
    };
    storage.setItem(STORAGE_KEY, JSON.stringify(payload));
  } catch {
    // Graceful degradation when sessionStorage is blocked (EX-25)
  }
}

export function consumeResumeNotice(
  currentPath: string,
  storage: StorageLike | null = getDefaultStorage(),
  nowMs: number = Date.now(),
): string | null {
  if (!storage) return null;
  try {
    const raw = storage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredResumeNotice>;
    if (
      typeof parsed.message !== 'string' ||
      typeof parsed.targetPath !== 'string' ||
      typeof parsed.createdAt !== 'number'
    ) {
      storage.removeItem(STORAGE_KEY);
      return null;
    }
    if (nowMs - parsed.createdAt > NOTICE_TTL_MS) {
      storage.removeItem(STORAGE_KEY);
      return null;
    }
    if (normalizeRoutePath(currentPath) !== normalizeRoutePath(parsed.targetPath)) {
      return null;
    }
    storage.removeItem(STORAGE_KEY);
    return parsed.message;
  } catch {
    return null;
  }
}
