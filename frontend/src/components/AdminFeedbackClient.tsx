'use client';

import { useEffect, useState } from 'react';
import { ApiClientError, type PaginationMeta } from '@/lib/api-client';
import {
  listModerationComments, listModerationReports, type ModerationComment, type ModerationFilter,
  resolveCommentReports, setCommentHidden,
} from '@/lib/feedback-client';
import { AdminShell } from './AdminShell';
import layout from './AdminShell.module.css';
import styles from './AdminAnalytics.module.css';

const dateFormat = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });

export function AdminFeedbackClient() {
  return <AdminShell>{() => <ModerationQueue />}</AdminShell>;
}

function ModerationQueue() {
  const [filter, setFilter] = useState<ModerationFilter>('reported');
  const [page, setPage] = useState(1);
  const [revision, setRevision] = useState(0);
  const [response, setResponse] = useState<Awaited<ReturnType<typeof listModerationComments>> | null>(null);
  const [error, setError] = useState('');
  const [status, setStatus] = useState('');

  useEffect(() => {
    const request = new AbortController();
    listModerationComments(filter, page, request.signal)
      .then((result) => {
        if (page > 1 && result.data.length === 0) {
          setPage(Math.max(1, result.pagination?.totalPages ?? 1));
          return;
        }
        setResponse(result);
        setError('');
      })
      .catch((err: unknown) => {
        if (!request.signal.aborted) setError(formatError(err, 'Không thể tải danh sách bình luận.'));
      });
    return () => request.abort();
  }, [filter, page, revision]);

  function refresh() {
    setRevision((current) => current + 1);
    setError('');
  }

  function changePage(next: number) {
    setPage(next);
    setResponse(null);
    setError('');
  }

  function onChange(message: string) {
    setStatus(message);
    refresh();
  }

  return (
    <section>
      <header className={layout.pageHeader}>
        <div>
          <h1>Kiểm duyệt bình luận</h1>
          <p className={layout.pageSubtitle}>Xem nội dung, xử lý báo cáo và quản lý hiển thị.</p>
        </div>
        <label className={styles.selectField}>
          Hiển thị
          <select value={filter} onChange={(event) => { setFilter(event.target.value as ModerationFilter); changePage(1); }}>
            <option value="reported">Có báo cáo chưa xử lý</option>
            <option value="hidden">Đang ẩn</option>
            <option value="all">Tất cả bình luận</option>
          </select>
        </label>
      </header>
      {status && <p role="status" className={`${layout.alert} ${layout.alertSuccess}`}>{status}</p>}
      {error && <div role="alert" className={`${layout.alert} ${layout.alertError}`}>
        <span>{error}</span><button type="button" className={layout.btnSecondary} onClick={refresh}>Thử lại</button>
      </div>}
      {!response && !error && <p role="status" className={layout.pageSubtitle}>Đang tải bình luận…</p>}
      {response && (response.data.length ? (
        <ul className={styles.moderationList}>
          {response.data.map((comment) => <ModerationCard key={comment.id} comment={comment} onChange={onChange} />)}
        </ul>
      ) : <p className={layout.card}>Không có bình luận phù hợp.</p>)}
      <Pagination pagination={response?.pagination} onPage={changePage} label="Trang kiểm duyệt" />
    </section>
  );
}

function ModerationCard({ comment, onChange }: { comment: ModerationComment; onChange: (message: string) => void }) {
  const [reportsOpen, setReportsOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function mutate(action: () => Promise<void>, status: string) {
    setBusy(true);
    setError('');
    try {
      await action();
      onChange(status);
    } catch (err) {
      setError(formatError(err, 'Không thể cập nhật bình luận.'));
    } finally {
      setBusy(false);
    }
  }

  function toggleHidden() {
    return mutate(() => setCommentHidden(comment.id, !comment.hidden), comment.hidden ? 'Đã khôi phục bình luận.' : 'Đã ẩn bình luận.');
  }

  return (
    <li className={layout.card}>
      <article className={styles.moderationCard}>
        <header>
          <h2>{comment.bookTitle}{comment.chapterTitle && ` · ${comment.chapterTitle}`}</h2>
          <p className={layout.pageSubtitle}>
            {comment.parentId ? 'Trả lời' : 'Bình luận'} của {comment.author} ·{' '}
            <time dateTime={comment.createdAt}>{dateFormat.format(new Date(comment.createdAt))}</time>
          </p>
        </header>
        <p className={styles.commentBody}>{comment.body}</p>
        <p className={layout.pageSubtitle}>
          {comment.hidden ? 'Đang ẩn' : comment.threadHidden ? 'Bình luận gốc đang ẩn' : 'Đang hiển thị'} · {comment.openReportCount} báo cáo chưa xử lý
        </p>
        <div className={styles.controlRow}>
          <button type="button" className={comment.hidden ? layout.btnSecondary : layout.btnDangerOutline} disabled={busy} onClick={toggleHidden}>
            {comment.hidden ? 'Hiển thị lại' : 'Ẩn bình luận'}
          </button>
          {comment.reportCount > 0 && <button type="button" className={layout.btnSecondary} aria-expanded={reportsOpen} onClick={() => setReportsOpen(!reportsOpen)}>
            {reportsOpen ? 'Đóng báo cáo' : `Xem báo cáo (${comment.reportCount})`}
          </button>}
          {comment.openReportCount > 0 && (
            <button type="button" className={layout.btnSecondary} disabled={busy}
              onClick={() => mutate(() => resolveCommentReports(comment.id), 'Đã đánh dấu các báo cáo là đã xử lý.')}>
              Đánh dấu đã xử lý
            </button>
          )}
        </div>
        {error && <p className={`${layout.alert} ${layout.alertError}`} role="alert">{error}</p>}
        {reportsOpen && <ReportList key={comment.openReportCount} id={comment.id} />}
      </article>
    </li>
  );
}

function ReportList({ id }: { id: string }) {
  const [page, setPage] = useState(1);
  const [retry, setRetry] = useState(0);
  const [response, setResponse] = useState<Awaited<ReturnType<typeof listModerationReports>> | null>(null);
  const [error, setError] = useState('');

  useEffect(() => {
    const request = new AbortController();
    listModerationReports(id, page, request.signal)
      .then((result) => { setResponse(result); setError(''); })
      .catch((err: unknown) => {
        if (!request.signal.aborted) setError(formatError(err, 'Không thể tải nội dung báo cáo.'));
      });
    return () => request.abort();
  }, [id, page, retry]);

  if (error) return <div role="alert" className={`${layout.alert} ${layout.alertError}`}>
    <span>{error}</span><button className={layout.btnSecondary} type="button" onClick={() => setRetry(retry + 1)}>Thử lại</button>
  </div>;
  if (!response) return <p role="status">Đang tải báo cáo…</p>;

  return (
    <div className={styles.reports}>
      <h3>Lý do báo cáo</h3>
      <ul>
        {response.data.map((report, index) => (
          <li key={`${report.createdAt}-${index}`}>
            <p className={styles.commentBody}>{report.reason}</p>
            <p className={layout.pageSubtitle}>{report.reporter} · {dateFormat.format(new Date(report.createdAt))} · {report.resolved ? 'Đã xử lý' : 'Chưa xử lý'}</p>
          </li>
        ))}
      </ul>
      <Pagination pagination={response.pagination} onPage={(next) => { setPage(next); setResponse(null); }} label="Trang báo cáo" />
    </div>
  );
}

function Pagination({ pagination, onPage, label }: { pagination?: PaginationMeta; onPage: (page: number) => void; label: string }) {
  if (!pagination || pagination.totalPages < 2) return null;
  return (
    <nav aria-label={label} className={styles.controlRow}>
      <button className={layout.btnSecondary} type="button" disabled={!pagination.hasPreviousPage} onClick={() => onPage(pagination.page - 1)}>Trang trước</button>
      <span>{pagination.page}/{pagination.totalPages}</span>
      <button className={layout.btnSecondary} type="button" disabled={!pagination.hasNextPage} onClick={() => onPage(pagination.page + 1)}>Trang sau</button>
    </nav>
  );
}

function formatError(error: unknown, fallback: string) {
  return error instanceof ApiClientError ? error.message : fallback;
}
