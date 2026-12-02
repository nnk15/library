'use client';

import { AlertCircle, ChevronLeft, ChevronRight, Clock, PlayCircle, RotateCcw, Trash2 } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import {
  deleteHistory,
  listHistory,
  resolveResumeReading,
  type HistoryItemDto,
} from '@/lib/account-client';
import { ApiClientError, type PaginationMeta } from '@/lib/api-client';
import { planResumeNavigation, saveResumeNotice } from '@/lib/resume-notice';
import { AccountShell } from './AccountShell';
import { BookCover } from './BookCover';
import { ConfirmDialog } from './ConfirmDialog';
import bookStyles from './AdminBook.module.css';
import styles from './AdminShell.module.css';

export function AccountHistoryClient() {
  const router = useRouter();
  const [items, setItems] = useState<HistoryItemDto[]>([]);
  const [pagination, setPagination] = useState<PaginationMeta | null>(null);
  const [page, setPage] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [deleteTarget, setDeleteTarget] = useState<HistoryItemDto | null>(null);
  const [deleting, setDeleting] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await listHistory(page, 12);
      setItems(res.data);
      setPagination(res.pagination ?? null);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể tải lịch sử đọc lúc này.');
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  async function handleResume(item: HistoryItemDto) {
    setNotice(null);
    setError(null);
    try {
      const res = await resolveResumeReading(item.bookId);
      const plan = planResumeNavigation(res, '/account/history', {
        chapterUnavailable: copy.ui_copy.exceptions['EX-12'],
        bookUnavailable: copy.ui_copy.exceptions['EX-11'],
      });
      if (plan.action === 'navigate' && plan.url) {
        if (plan.notice) {
          saveResumeNotice(plan.notice, plan.url);
        }
        router.push(plan.url);
        return;
      }
      if (plan.notice) {
        setNotice(plan.notice);
      }
    } catch {
      setError('Không thể kiểm tra điểm đọc tiếp lúc này.');
    }
  }

  async function handleConfirmDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    setError(null);
    setNotice(null);
    try {
      await deleteHistory(deleteTarget.bookId);
      const removedTitle = deleteTarget.bookTitle;
      setDeleteTarget(null);
      setNotice(`Đã xóa lịch sử đọc của "${removedTitle}" (không ảnh hưởng Tủ sách cá nhân).`);
      if (items.length === 1 && page > 1) {
        setPage((p) => p - 1);
      } else {
        await loadData();
      }
    } catch (err) {
      setDeleteTarget(null);
      setError(err instanceof ApiClientError ? err.message : 'Không thể xóa lịch sử đọc.');
    } finally {
      setDeleting(false);
    }
  }

  return (
    <AccountShell>
      {() => (
        <section className={styles.card}>
          <h1>Lịch sử đọc</h1>
          <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-5)' }}>
            Lưu tự động chương bạn truy cập gần nhất cho từng cuốn sách (BR-12, BR-22).
          </p>

          {notice && (
            <div role="status" aria-live="polite" className={`${styles.alert} ${styles.alertSuccess}`}>
              <span>{notice}</span>
            </div>
          )}

          {error && (
            <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                <AlertCircle size={16} aria-hidden="true" />
                <span>{error}</span>
              </span>
              <button type="button" onClick={loadData} className={styles.btnDangerOutline}>
                <RotateCcw size={14} aria-hidden="true" />
                <span>Thử lại</span>
              </button>
            </div>
          )}

          {loading ? (
            <p role="status" className={styles.pageSubtitle}>
              Đang tải lịch sử đọc…
            </p>
          ) : items.length === 0 ? (
            <div style={{ textAlign: 'center', paddingBlock: 'var(--space-6)' }}>
              <Clock size={32} style={{ color: 'var(--color-muted)', marginBottom: '8px' }} aria-hidden="true" />
              <p style={{ color: 'var(--color-muted)', marginBottom: 'var(--space-4)' }}>
                {copy.ui_copy.exceptions['EX-23-history']}
              </p>
              <Link href="/books" className={styles.btnPrimary}>
                Khám phá kho sách
              </Link>
            </div>
          ) : (
            <>
              <div className={styles.tableWrap}>
                <table className={styles.table}>
                  <thead>
                    <tr>
                      <th>Tác phẩm</th>
                      <th>Chương gần nhất</th>
                      <th>Thao tác</th>
                    </tr>
                  </thead>
                  <tbody>
                    {items.map((item) => (
                      <tr key={item.bookId}>
                        <td>
                          <div className={bookStyles.bookCell}>
                            <BookCover
                              title={item.bookTitle}
                              authorName={item.authorName}
                              language={item.language}
                              coverImageUrl={item.coverImageUrl}
                              variant="thumb"
                            />
                            <div className={bookStyles.bookMeta}>
                              {item.bookAvailable ? (
                                <Link href={`/books/${encodeURIComponent(item.bookSlug)}`} className={bookStyles.bookTitle}>
                                  {item.bookTitle}
                                </Link>
                              ) : (
                                <span className={bookStyles.bookTitle}>{item.bookTitle}</span>
                              )}
                              <span className={styles.pageSubtitle}>{item.authorName}</span>
                            </div>
                          </div>
                        </td>
                        <td>
                          {!item.bookAvailable ? (
                            <span className={`${bookStyles.pill} ${bookStyles.pillHidden}`}>Sách không còn công khai</span>
                          ) : item.chapterAvailable && item.lastChapterNumber ? (
                            <span>
                              <strong>Chương {item.lastChapterNumber}</strong>: {item.lastChapterTitle}
                            </span>
                          ) : (
                            <span className={`${bookStyles.pill} ${bookStyles.pillHidden}`}>
                              Chương trước đó không còn khả dụng
                            </span>
                          )}
                        </td>
                        <td>
                          <div className={styles.rowActions}>
                            <button
                              type="button"
                              onClick={() => handleResume(item)}
                              className={styles.btnPrimary}
                            >
                              <PlayCircle size={15} aria-hidden="true" />
                              <span>Đọc tiếp</span>
                            </button>
                            <button
                              type="button"
                              onClick={() => setDeleteTarget(item)}
                              className={styles.btnDangerOutline}
                            >
                              <Trash2 size={14} aria-hidden="true" />
                              <span>Xóa lịch sử</span>
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              {pagination && pagination.totalPages > 1 && (
                <nav aria-label="Phân trang lịch sử đọc" className={bookStyles.paginationBar}>
                  <span className={styles.pageSubtitle}>
                    Trang <strong>{pagination.page}</strong> / {pagination.totalPages}
                  </span>
                  <div className={bookStyles.paginationActions}>
                    <button
                      type="button"
                      disabled={!pagination.hasPreviousPage}
                      onClick={() => setPage((p) => Math.max(1, p - 1))}
                      className={styles.btnSecondary}
                    >
                      <ChevronLeft size={16} aria-hidden="true" />
                      <span>Trang trước</span>
                    </button>
                    <button
                      type="button"
                      disabled={!pagination.hasNextPage}
                      onClick={() => setPage((p) => p + 1)}
                      className={styles.btnSecondary}
                    >
                      <span>Trang sau</span>
                      <ChevronRight size={16} aria-hidden="true" />
                    </button>
                  </div>
                </nav>
              )}
            </>
          )}

          <ConfirmDialog
            open={deleteTarget !== null}
            title="Xác nhận xóa lịch sử đọc"
            description={
              deleteTarget ? (
                <>
                  Xóa tiến độ đọc của cuốn sách <strong>{deleteTarget.bookTitle}</strong> khỏi lịch sử cá nhân? Tủ sách
                  (Bookmark) của bạn sẽ không bị ảnh hưởng.
                </>
              ) : null
            }
            confirmLabel="Xóa lịch sử"
            confirmingLabel="Đang xóa…"
            confirming={deleting}
            confirmIcon={<Trash2 size={15} aria-hidden="true" />}
            onCancel={() => setDeleteTarget(null)}
            onConfirm={handleConfirmDelete}
          />
        </section>
      )}
    </AccountShell>
  );
}
