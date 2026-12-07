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

const SETTINGS_KEY = 'library_reading_settings';

export interface ReadingSettings {
  fontSize: number;
  theme: 'system' | 'sepia';
  font: 'serif' | 'sans';
  lineHeight: number;
  width: 'narrow' | 'normal' | 'wide';
  speechRate: number;
  autoNext: boolean;
}

export const DEFAULT_READING_SETTINGS: ReadingSettings = {
  fontSize: DEFAULT_READING_FONT_SIZE,
  theme: 'system',
  font: 'serif',
  lineHeight: 1.8,
  width: 'normal',
  speechRate: 1,
  autoNext: false,
};

export function readReadingSettings(storage?: Pick<Storage, 'getItem'>) {
  try {
    const store = storage ?? (typeof window !== 'undefined' ? window.localStorage : undefined);
    if (!store) return { settings: DEFAULT_READING_SETTINGS, storageError: false };
    const legacy = readStoredFontSize(store);
    const stored = JSON.parse(store.getItem(SETTINGS_KEY) ?? 'null') as Partial<ReadingSettings> | null;
    const settings: ReadingSettings = {
      fontSize: typeof stored?.fontSize === 'number' ? clampFontSize(stored.fontSize) : legacy.fontSize,
      theme: stored?.theme === 'sepia' ? 'sepia' : 'system',
      font: stored?.font === 'sans' ? 'sans' : 'serif',
      lineHeight: [1.5, 1.8, 2, 2.2].includes(stored?.lineHeight ?? 0) ? stored!.lineHeight! : 1.8,
      width: stored?.width === 'narrow' || stored?.width === 'wide' ? stored.width : 'normal',
      speechRate: [0.75, 1, 1.25, 1.5, 2].includes(stored?.speechRate ?? 0) ? stored!.speechRate! : 1,
      autoNext: stored?.autoNext === true,
    };
    return { settings, storageError: legacy.storageError };
  } catch {
    return { settings: DEFAULT_READING_SETTINGS, storageError: true };
  }
}

export function saveReadingSettings(settings: ReadingSettings, storage?: Pick<Storage, 'setItem'>): boolean {
  try {
    const store = storage ?? (typeof window !== 'undefined' ? window.localStorage : undefined);
    store?.setItem(SETTINGS_KEY, JSON.stringify(settings));
    return true;
  } catch {
    return false;
  }
}

export function chapterProgress(position: number, start: number, travel: number): number {
  if (travel <= 0) return position >= start ? 100 : 0;
  return Math.max(0, Math.min(100, Math.round((position - start) / travel * 1_000) / 10));
}

export function chapterScrollTarget(percentage: number, start: number, travel: number): number {
  return start + Math.max(0, Math.min(100, percentage)) / 100 * Math.max(0, travel);
}

export function chapterArrowDirection(
  event: Pick<KeyboardEvent, 'key'> & Partial<KeyboardEvent>, interactive: boolean, selected: boolean,
): 'previousChapter' | 'nextChapter' | null {
  if (interactive || selected || event.defaultPrevented || event.repeat || event.isComposing
    || event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return null;
  if (event.key === 'ArrowLeft') return 'previousChapter';
  if (event.key === 'ArrowRight') return 'nextChapter';
  return null;
}

export interface ChapterParagraph {
  text: string;
  start: number;
}

export function chapterParagraphs(content: string): ChapterParagraph[] {
  const paragraphs: ChapterParagraph[] = [];
  let offset = 0;
  for (const raw of content.split(/((?:\r?\n){2,})/)) {
    const trimmed = raw.trim();
    if (trimmed) {
      paragraphs.push({ start: offset + raw.length - raw.trimStart().length, text: trimmed });
    }
    offset += raw.length;
  }
  return paragraphs;
}

export function highlightSegments(
  paragraph: ChapterParagraph,
  highlights: { id: string; startOffset: number; endOffset: number }[],
): { start: number; text: string; ids: string[] }[] {
  const end = paragraph.start + paragraph.text.length;
  const overlapping = highlights.filter((item) => item.startOffset < end && item.endOffset > paragraph.start);
  const cuts = new Set([paragraph.start, end]);
  for (const item of overlapping) {
    cuts.add(Math.max(paragraph.start, item.startOffset));
    cuts.add(Math.min(end, item.endOffset));
  }
  const boundaries = [...cuts].sort((left, right) => left - right);
  return boundaries.slice(0, -1).map((start, index) => ({
    start,
    text: paragraph.text.slice(start - paragraph.start, boundaries[index + 1] - paragraph.start),
    ids: overlapping.filter((item) => item.startOffset <= start && item.endOffset > start).map((item) => item.id),
  }));
}

export function speechChunks(content: string): string[] {
  const compact = content.trim().replace(/\s+/g, ' ');
  const chunks: string[] = [];
  let offset = 0;
  while (offset < compact.length) {
    const limit = Math.min(offset + 240, compact.length);
    let end = limit;
    if (limit < compact.length) {
      const split = compact.lastIndexOf(' ', limit);
      if (split > offset) end = split;
      else if (/[\uD800-\uDBFF]/.test(compact.charAt(end - 1))) end--;
    }
    chunks.push(compact.slice(offset, end));
    offset = compact.charAt(end) === ' ' ? end + 1 : end;
  }
  return chunks;
}
