export const READING_FONT_SIZE_KEY = 'library_reading_font_size';
export const MIN_READING_FONT_SIZE = 14;
export const MAX_READING_FONT_SIZE = 30;
export const READING_FONT_SIZE_STEP = 2;
export const DEFAULT_READING_FONT_SIZE = 20;

export function clampFontSize(value: number): number {
  if (!Number.isFinite(value)) return DEFAULT_READING_FONT_SIZE;
  const rounded = Math.round(value / READING_FONT_SIZE_STEP) * READING_FONT_SIZE_STEP;
  return Math.min(MAX_READING_FONT_SIZE, Math.max(MIN_READING_FONT_SIZE, rounded));
}

export function readStoredFontSize(storage?: Pick<Storage, 'getItem'>): {
  fontSize: number;
  storageError: boolean;
} {
  try {
    const store = storage ?? (typeof window !== 'undefined' ? window.localStorage : undefined);
    if (!store) return { fontSize: DEFAULT_READING_FONT_SIZE, storageError: false };
    const raw = store.getItem(READING_FONT_SIZE_KEY);
    if (!raw) return { fontSize: DEFAULT_READING_FONT_SIZE, storageError: false };
    const parsed = Number(raw);
    if (!Number.isFinite(parsed)) return { fontSize: DEFAULT_READING_FONT_SIZE, storageError: false };
    return { fontSize: clampFontSize(parsed), storageError: false };
  } catch {
    return { fontSize: DEFAULT_READING_FONT_SIZE, storageError: true };
  }
}

export function saveStoredFontSize(
  fontSize: number,
  storage?: Pick<Storage, 'setItem'>,
): { fontSize: number; storageError: boolean } {
  const clamped = clampFontSize(fontSize);
  try {
    const store = storage ?? (typeof window !== 'undefined' ? window.localStorage : undefined);
    if (store) {
      store.setItem(READING_FONT_SIZE_KEY, String(clamped));
    }
    return { fontSize: clamped, storageError: false };
  } catch {
    return { fontSize: clamped, storageError: true };
  }
}
