import { apiFetch, ApiClientError } from './api-client';
import { apiMutate, fetchCsrfToken } from './auth-client';

const ENDPOINT = '/api/v1/account/reading';

export type HighlightColor = 'yellow' | 'green' | 'pink';

export const HIGHLIGHT_COLORS: { value: HighlightColor; label: string }[] = [
  { value: 'yellow', label: 'Vàng' }, { value: 'green', label: 'Xanh' }, { value: 'pink', label: 'Hồng' },
];

export interface ChapterQuote {
  startOffset: number;
  endOffset: number;
  quote: string;
}

export interface ReadingNote extends ChapterQuote {
  id: string;
  chapterId: string;
  chapterNumber: number;
  chapterTitle: string;
  chapterSlug: string;
  bookTitle: string;
  bookSlug: string;
  chapterAvailable: boolean;
  note: string;
  color: HighlightColor;
  createdAt: string;
}

export function chapterHref(bookSlug: string, chapterSlug: string): string {
  return `/books/${encodeURIComponent(bookSlug)}/chapters/${encodeURIComponent(chapterSlug)}`;
}

export async function getChapterPosition(chapterId: string): Promise<number> {
  const result = await apiFetch<{ percentage: number }>(`${ENDPOINT}/progress/${chapterId}`);
  return result.data.percentage;
}

export async function saveChapterPosition(chapterId: string, percentage: number): Promise<void> {
  const send = (csrf: Awaited<ReturnType<typeof fetchCsrfToken>>) => apiFetch(`${ENDPOINT}/progress/${chapterId}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
    keepalive: true,
    body: JSON.stringify({ percentage }),
  });
  try {
    await send(await fetchCsrfToken());
  } catch (error) {
    if (!(error instanceof ApiClientError) || error.status !== 403 || error.code !== 'CSRF_INVALID') throw error;
    await send(await fetchCsrfToken(true));
  }
}

export function listReadingNotes(page = 1, chapterId?: string) {
  const query = new URLSearchParams({ page: String(page), pageSize: chapterId ? '100' : '12' });
  if (chapterId) query.set('chapterId', chapterId);
  return apiFetch<ReadingNote[]>(`${ENDPOINT}/notes?${query}`);
}

export function createReadingNote(chapterId: string, quote: ChapterQuote, note: string, color: HighlightColor) {
  return apiMutate<ReadingNote>(`${ENDPOINT}/notes`, { body: { chapterId, ...quote, note, color } });
}

export function updateReadingNote(id: string, note: string, color: HighlightColor) {
  return apiMutate<ReadingNote>(`${ENDPOINT}/notes/${id}`, { method: 'PATCH', body: { note, color } });
}

export function deleteReadingNote(id: string) {
  return apiMutate<void>(`${ENDPOINT}/notes/${id}`, { method: 'DELETE' });
}
