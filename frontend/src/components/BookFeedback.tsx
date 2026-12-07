'use client';

import { Star } from 'lucide-react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { type FormEvent, useEffect, useId, useMemo, useState } from 'react';
import { ApiClientError, type PaginationMeta } from '@/lib/api-client';
import { getSessionState } from '@/lib/auth-client';
import {
  type FeedbackComment, type FeedbackTarget, getReaderRating, listFeedback, listReplies,
  postComment, reportComment, saveRating,
} from '@/lib/feedback-client';
import styles from './BookFeedback.module.css';

const SCORES = [1, 2, 3, 4, 5];
const dateFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });
const ratingFormat = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });

function message(error: unknown, fallback: string) {
  return error instanceof ApiClientError ? error.message : fallback;
}

export function BookFeedback(props: FeedbackTarget) {
  return <FeedbackPanel key={`${props.bookId}/${props.chapterId ?? ''}`} {...props} />;
}

function FeedbackPanel({ bookId, chapterId }: FeedbackTarget) {
  const target = useMemo(() => ({ bookId, chapterId }), [bookId, chapterId]);
  const pathname = usePathname();
  const heading = useId();
  const ratingName = useId();
  const [page, setPage] = useState(1);
  const [revision, setRevision] = useState(0);
  const [response, setResponse] = useState<Awaited<ReturnType<typeof listFeedback>> | null>(null);
  const [feedbackError, setFeedbackError] = useState('');
  const [session, setSession] = useState<'checking' | 'reader' | 'guest' | 'other'>('checking');
  const [score, setScore] = useState<number | null>(null);
  const [ratingStatus, setRatingStatus] = useState('');
  const [ratingError, setRatingError] = useState('');
  const [savingRating, setSavingRating] = useState(false);

  useEffect(() => {
    const request = new AbortController();
    listFeedback(target, page, request.signal)
      .then((result) => {
        setResponse(result);
        setFeedbackError('');
      })
      .catch((error: unknown) => {
        if (!request.signal.aborted) {
          setResponse(null);
          setFeedbackError(message(error, 'Không thể tải đánh giá và bình luận.'));
        }
      });
    return () => request.abort();
  }, [target, page, revision]);

  useEffect(() => {
    const request = new AbortController();
    async function loadReader() {
      const current = await getSessionState();
      if (request.signal.aborted) return;
      if (current.user?.role !== 'reader') {
        setSession(current.status === 'guest' ? 'guest' : 'other');
        return;
      }
      try {
        const result = await getReaderRating(target, request.signal);
        setScore(result.data.score);
      } catch (error) {
        if (!request.signal.aborted) setRatingError(message(error, 'Không thể tải đánh giá của bạn.'));
      } finally {
        if (!request.signal.aborted) setSession('reader');
      }
    }
    void loadReader();
    return () => request.abort();
  }, [target]);

  function refresh() {
    setRevision((current) => current + 1);
  }

  function changePage(next: number) {
    setPage(next);
    setResponse(null);
    setFeedbackError('');
  }

  async function submitRating(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (score === null || savingRating) return;
    setSavingRating(true);
    setRatingStatus('');
    setRatingError('');
    try {
      await saveRating(target, score);
      setRatingStatus('Đã lưu đánh giá của bạn.');
      refresh();
    } catch (error) {
      setRatingError(message(error, 'Không thể lưu đánh giá.'));
    } finally {
      setSavingRating(false);
    }
  }

  const canWrite = session === 'reader';
  const summary = response?.data.rating;
  const comments = response?.data.comments;

  return (
    <section className={styles.panel} aria-labelledby={heading}>
      <h2 id={heading}>Đánh giá và bình luận</h2>
      {summary && (
        <p className={styles.summary}>
          <Star size={18} aria-hidden="true" />
          {summary.count > 0
            ? <><strong>{ratingFormat.format(summary.average)}/5</strong> <span>· {ratingFormat.format(summary.count)} lượt đánh giá</span></>
            : 'Chưa có đánh giá.'}
        </p>
      )}
      {session === 'guest' && (
        <p><Link href={`/login?next=${encodeURIComponent(pathname || '/books')}`}>Đăng nhập</Link> để đánh giá, bình luận và gửi báo cáo.</p>
      )}
      {canWrite && (
        <>
          <form onSubmit={submitRating} className={styles.form}>
            <fieldset className={styles.scoreField} disabled={savingRating}>
              <legend>Đánh giá của bạn</legend>
              {SCORES.map((value) => (
                <label key={value} className={styles.score}>
                  <input
                    type="radio" name={ratingName} value={value} checked={score === value}
                    onChange={() => { setScore(value); setRatingStatus(''); }} aria-label={`${value} sao`}
                  />
                  <Star size={22} aria-hidden="true" fill={value <= (score ?? 0) ? 'currentColor' : 'none'} />
                </label>
              ))}
            </fieldset>
            <button className={styles.submit} type="submit" disabled={score === null || savingRating}>Lưu đánh giá</button>
            {ratingStatus && <p role="status">{ratingStatus}</p>}
            {ratingError && <p role="alert" className={styles.error}>{ratingError}</p>}
          </form>
          <CommentComposer
            target={target}
            onSent={() => { if (page === 1) refresh(); else changePage(1); }}
          />
        </>
      )}
      {feedbackError ? (
        <p role="alert" className={styles.error}>
          {feedbackError} <button className={styles.link} type="button" onClick={refresh}>Thử lại</button>
        </p>
      ) : !comments ? <p role="status">Đang tải đánh giá và bình luận…</p> : null}
      {comments && (comments.length > 0 ? (
        <ol className={styles.comments}>
          {comments.map((comment) => (
            <Thread key={comment.id} target={target} comment={comment} canWrite={canWrite} onReply={refresh} />
          ))}
        </ol>
      ) : <p>Chưa có bình luận.</p>)}
      <Pagination pagination={response?.pagination} onPage={changePage} label="Trang bình luận" />
    </section>
  );
}

function Thread({ target, comment, canWrite, onReply }: {
  target: FeedbackTarget; comment: FeedbackComment; canWrite: boolean; onReply: () => void;
}) {
  const [expanded, setExpanded] = useState(false);
  const [composing, setComposing] = useState(false);
  const [revision, setRevision] = useState(0);
  const repliesId = useId();

  return (
    <li className={styles.thread}>
      <CommentText comment={comment} />
      <div className={styles.actions}>
        {canWrite && (
          <button type="button" className={styles.link} onClick={() => setComposing(!composing)} aria-expanded={composing}>
            Trả lời
          </button>
        )}
        {comment.replyCount > 0 && (
          <button type="button" className={styles.link} onClick={() => setExpanded(!expanded)} aria-expanded={expanded} aria-controls={repliesId}>
            {expanded ? 'Ẩn trả lời' : `Xem ${comment.replyCount} trả lời`}
          </button>
        )}
      </div>
      {canWrite && <ReportControl target={target} id={comment.id} />}
      {composing && canWrite && (
        <CommentComposer target={target} parentId={comment.id} onSent={() => {
          setComposing(false);
          setExpanded(true);
          setRevision((current) => current + 1);
          onReply();
        }} />
      )}
      {expanded && (
        <div id={repliesId} className={styles.replies}>
          <Replies target={target} id={comment.id} canWrite={canWrite} revision={revision} />
        </div>
      )}
    </li>
  );
}

function Replies({ target, id, canWrite, revision }: { target: FeedbackTarget; id: string; canWrite: boolean; revision: number }) {
  const [page, setPage] = useState(1);
  const [retry, setRetry] = useState(0);
  const [response, setResponse] = useState<Awaited<ReturnType<typeof listReplies>> | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    const request = new AbortController();
    listReplies(target, id, page, request.signal)
      .then((result) => { setResponse(result); setError(''); })
      .catch((err: unknown) => {
        if (!request.signal.aborted) {
          setResponse(null);
          setError(message(err, 'Không thể tải trả lời.'));
        }
      });
    return () => request.abort();
  }, [target, id, page, revision, retry]);

  if (error) return <p role="alert" className={styles.error}>{error} <button type="button" className={styles.link} onClick={() => setRetry(retry + 1)}>Thử lại</button></p>;
  if (!response) return <p role="status">Đang tải trả lời…</p>;
  return (
    <>
      {response.data.length > 0 ? (
        <ol className={styles.comments}>
          {response.data.map((reply) => (
            <li key={reply.id} className={styles.thread}>
              <CommentText comment={reply} />
              {canWrite && <ReportControl target={target} id={reply.id} />}
            </li>
          ))}
        </ol>
      ) : <p>Chưa có trả lời.</p>}
      <Pagination pagination={response.pagination} onPage={(next) => { setPage(next); setResponse(null); }} label="Trang trả lời" />
    </>
  );
}

function CommentText({ comment }: { comment: FeedbackComment }) {
  return (
    <>
      <div className={styles.commentMeta}>
        <strong>{comment.author}</strong>
        <time dateTime={comment.createdAt}>{dateFormat.format(new Date(comment.createdAt))}</time>
      </div>
      <p className={styles.body}>{comment.body}</p>
    </>
  );
}

function CommentComposer({ target, parentId, onSent }: { target: FeedbackTarget; parentId?: string; onSent: () => void }) {
  const id = useId();
  const [body, setBody] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!body.trim() || busy) return;
    setBusy(true);
    setError('');
    try {
      await postComment(target, body.trim(), parentId);
      setBody('');
      onSent();
    } catch (err) {
      setError(message(err, 'Không thể gửi bình luận.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className={styles.form}>
      <label htmlFor={id}>{parentId ? 'Nội dung trả lời' : 'Bình luận của bạn'}</label>
      <textarea id={id} rows={3} value={body} onChange={(event) => setBody(event.target.value)} maxLength={2000} required disabled={busy} />
      <button className={styles.submit} type="submit" disabled={busy || !body.trim()}>{parentId ? 'Gửi trả lời' : 'Gửi bình luận'}</button>
      {error && <p role="alert" className={styles.error}>{error}</p>}
    </form>
  );
}

function ReportControl({ target, id }: { target: FeedbackTarget; id: string }) {
  const reasonId = useId();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState('');

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!reason.trim() || busy) return;
    setBusy(true);
    setError('');
    try {
      await reportComment(target, id, reason.trim());
      setSent(true);
    } catch (err) {
      setError(message(err, 'Không thể gửi báo cáo.'));
    } finally {
      setBusy(false);
    }
  }

  if (sent) return <p role="status">Đã gửi báo cáo.</p>;
  return (
    <>
      <button className={styles.link} type="button" onClick={() => setOpen(!open)} aria-expanded={open}>{open ? 'Hủy báo cáo' : 'Báo cáo'}</button>
      {open && (
        <form onSubmit={submit} className={styles.form}>
          <label htmlFor={reasonId}>Lý do báo cáo</label>
          <textarea id={reasonId} rows={2} value={reason} onChange={(event) => setReason(event.target.value)} maxLength={500} required disabled={busy} />
          <button className={styles.submit} type="submit" disabled={busy || !reason.trim()}>Gửi báo cáo</button>
          {error && <p role="alert" className={styles.error}>{error}</p>}
        </form>
      )}
    </>
  );
}

function Pagination({ pagination, onPage, label }: { pagination?: PaginationMeta; onPage: (page: number) => void; label: string }) {
  if (!pagination || pagination.totalPages < 2) return null;
  return (
    <nav className={styles.actions} aria-label={label}>
      <button type="button" className={styles.link} onClick={() => onPage(pagination.page - 1)} disabled={!pagination.hasPreviousPage}>Trang trước</button>
      <span>{pagination.page}/{pagination.totalPages}</span>
      <button type="button" className={styles.link} onClick={() => onPage(pagination.page + 1)} disabled={!pagination.hasNextPage}>Trang sau</button>
    </nav>
  );
}
