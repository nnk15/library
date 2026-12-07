'use client';

import { AlertCircle, Bookmark, ChevronLeft, ChevronRight, PlayCircle, RotateCcw, Trash2 } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useRef, useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import {
  listBookmarks,
  removeBookmark,
  resolveResumeReading,
  setBookmarkShelf,
  SHELF_LABELS,
  type BookmarkItemDto,
  type Shelf,
} from '@/lib/account-client';
import { ApiClientError, type PaginationMeta } from '@/lib/api-client';
import { planResumeNavigation, saveResumeNotice } from '@/lib/resume-notice';
import { AccountShell } from './AccountShell';
import { BookCover } from './BookCover';
import bookStyles from './AdminBook.module.css';
import styles from './AdminShell.module.css';

export function AccountBookshelfClient() {
  const router = useRouter();
  const [items, setItems] = useState<BookmarkItemDto[]>([]);
  const [pagination, setPagination] = useState<PaginationMeta | null>(null);
  const [page, setPage] = useState(1);
  const [shelf, setShelf] = useState<Shelf | ''>('');
  const loadSequence = useRef(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    const request = ++loadSequence.current;
    setLoading(true);
    setError(null);
    try {
      const res = await listBookmarks(page, 12, shelf);
      if (request !== loadSequence.current) return;
      setItems(res.data);
      setPagination(res.pagination ?? null);
    } catch (err) {
      if (request === loadSequence.current) {
        setError(err instanceof ApiClientError ? err.message : 'Không thể tải tủ sách lúc này.');
      }
    } finally {
      if (request === loadSequence.current) setLoading(false);
    }
  }, [page, shelf]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  async function handleRemove(item: BookmarkItemDto) {
    setBusyId(item.bookId);
    setNotice(null);
    setError(null);
    try {
      await removeBookmark(item.bookId);
      setNotice(`Đã bỏ lưu "${item.bookTitle}" khỏi tủ sách.`);
      if (items.length === 1 && page > 1) {
        setPage((p) => p - 1);
      } else {
        await loadData();
      }
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể bỏ lưu sách.');
    } finally {
      setBusyId(null);
    }
  }

  async function handleResume(item: BookmarkItemDto) {
    setNotice(null);
    setError(null);
    try {
      const res = await resolveResumeReading(item.bookId);
      const plan = planResumeNavigation(res, '/account/bookshelf', {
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
      setError('Không thể kiểm tra tiến độ đọc lúc này.');
    }
  }

  async function handleShelfChange(item: BookmarkItemDto, nextShelf: Shelf) {
    setBusyId(item.bookId);
    setError(null);
    setNotice(null);
    try {
      await setBookmarkShelf(item.bookId, nextShelf);
      if (shelf && items.length === 1 && page > 1) setPage(page - 1);
      else await loadData();
      setNotice(`Đã chuyển vào kệ ${SHELF_LABELS[nextShelf]}.`);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể đổi kệ sách.');
    } finally {
      setBusyId(null);
    }
  }

  return (
    <AccountShell>
      {() => (
        <section className={styles.card}>
          <h1>Tủ sách cá nhân</h1>
          <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-5)' }}>
            Sắp xếp các tác phẩm đã lưu theo kệ đọc của bạn.
          </p>
          <label htmlFor="bookshelf-filter">Kệ sách</label>
          <select
            id="bookshelf-filter"
            className={styles.btnSecondary}
            value={shelf}
            disabled={busyId !== null}
            onChange={event => {
              setPage(1);
              setShelf(event.target.value as Shelf | '');
            }}
          >
            <option value="">Tất cả sách đã lưu</option>
            {Object.entries(SHELF_LABELS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>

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
              Đang tải tủ sách…
            </p>
          ) : items.length === 0 ? (
            <div style={{ textAlign: 'center', paddingBlock: 'var(--space-6)' }}>
              <Bookmark size={32} style={{ color: 'var(--color-muted)', marginBottom: '8px' }} aria-hidden="true" />
              <p style={{ color: 'var(--color-muted)', marginBottom: 'var(--space-4)' }}>
                {copy.ui_copy.exceptions['EX-23-shelf']}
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
                      <th>Kệ sách</th>
                      <th>Trạng thái</th>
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
                          <select
                            className={styles.btnSecondary}
                            aria-label={`Kệ của ${item.bookTitle}`}
                            value={item.shelf}
                            disabled={busyId !== null}
                            onChange={event => void handleShelfChange(item, event.target.value as Shelf)}
                          >
                            {Object.entries(SHELF_LABELS).map(([value, label]) => (
                              <option key={value} value={value}>{label}</option>
                            ))}
                          </select>
                        </td>
                        <td>
                          {item.bookAvailable ? (
                            <span className={`${bookStyles.pill} ${bookStyles.pillPublished}`}>Đang công khai</span>
                          ) : (
                            <span className={`${bookStyles.pill} ${bookStyles.pillHidden}`}>Không còn công khai</span>
                          )}
                        </td>
                        <td>
                          <div className={styles.rowActions}>
                            {item.bookAvailable && (
                              <button
                                type="button"
                                onClick={() => handleResume(item)}
                                className={styles.btnPrimary}
                              >
                                <PlayCircle size={15} aria-hidden="true" />
                                <span>Đọc tiếp</span>
                              </button>
                            )}
                            <button
                              type="button"
                              disabled={busyId === item.bookId}
                              onClick={() => handleRemove(item)}
                              className={styles.btnDangerOutline}
                            >
                              <Trash2 size={14} aria-hidden="true" />
                              <span>Bỏ lưu</span>
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              {pagination && pagination.totalPages > 1 && (
                <nav aria-label="Phân trang tủ sách" className={bookStyles.paginationBar}>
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
        </section>
      )}
    </AccountShell>
  );
}
