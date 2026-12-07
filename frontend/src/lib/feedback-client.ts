import { apiFetch } from './api-client.ts';
import { apiMutate } from './auth-client.ts';

export type FeedbackTarget = { bookId: string; chapterId?: string };

export interface FeedbackComment {
  id: string;
  author: string;
  body: string;
  createdAt: string;
  replyCount: number;
}

interface FeedbackPage {
  rating: { average: number; count: number };
  comments: FeedbackComment[];
}

interface ReaderRating {
  score: number | null;
}

export type ModerationFilter = 'reported' | 'hidden' | 'all';

export interface ModerationComment {
  id: string;
  parentId: string | null;
  author: string;
  body: string;
  createdAt: string;
  bookTitle: string;
  chapterTitle: string | null;
  hidden: boolean;
  threadHidden: boolean;
  reportCount: number;
  openReportCount: number;
}

export interface ModerationReport {
  reporter: string;
  reason: string;
  createdAt: string;
  resolved: boolean;
}

function publicPath(target: FeedbackTarget) {
  return `/books/${encodeURIComponent(target.bookId)}/feedback`;
}

function accountPath(target: FeedbackTarget) {
  return `/account/feedback/${encodeURIComponent(target.bookId)}`;
}

function targetQuery(target: FeedbackTarget, page?: number) {
  const query = new URLSearchParams();
  if (target.chapterId) query.set('chapterId', target.chapterId);
  if (page !== undefined) query.set('page', String(page));
  return query.size ? `?${query.toString()}` : '';
}

export function listFeedback(target: FeedbackTarget, page: number, signal: AbortSignal) {
  return apiFetch<FeedbackPage>(`${publicPath(target)}${targetQuery(target, page)}`, { signal });
}

export function listReplies(target: FeedbackTarget, id: string, page: number, signal: AbortSignal) {
  return apiFetch<FeedbackComment[]>(
    `${publicPath(target)}/comments/${encodeURIComponent(id)}/replies${targetQuery(target, page)}`,
    { signal },
  );
}

export function getReaderRating(target: FeedbackTarget, signal: AbortSignal) {
  return apiFetch<ReaderRating>(`${accountPath(target)}/rating${targetQuery(target)}`, { signal });
}

export function saveRating(target: FeedbackTarget, score: number) {
  return apiMutate<ReaderRating>(`${accountPath(target)}/rating${targetQuery(target)}`, {
    method: 'PUT', body: { score },
  });
}

export function postComment(target: FeedbackTarget, body: string, parentId?: string) {
  return apiMutate<FeedbackComment>(`${accountPath(target)}/comments${targetQuery(target)}`, {
    body: { body, parentId },
  });
}

export function reportComment(target: FeedbackTarget, id: string, reason: string) {
  return apiMutate<void>(`${accountPath(target)}/comments/${encodeURIComponent(id)}/report${targetQuery(target)}`, {
    method: 'PUT', body: { reason },
  });
}

const MODERATION_PATH = '/admin/feedback/comments';

export function listModerationComments(filter: ModerationFilter, page: number, signal: AbortSignal) {
  return apiFetch<ModerationComment[]>(`${MODERATION_PATH}?filter=${filter}&page=${page}`, { signal });
}

export function listModerationReports(id: string, page: number, signal: AbortSignal) {
  return apiFetch<ModerationReport[]>(`${MODERATION_PATH}/${encodeURIComponent(id)}/reports?page=${page}`, { signal });
}

export function setCommentHidden(id: string, hidden: boolean) {
  return apiMutate<void>(`${MODERATION_PATH}/${encodeURIComponent(id)}`, { method: 'PATCH', body: { hidden } });
}

export function resolveCommentReports(id: string) {
  return apiMutate<void>(`${MODERATION_PATH}/${encodeURIComponent(id)}/reports/resolve`, { method: 'PUT' });
}
