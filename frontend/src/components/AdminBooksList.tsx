'use client';

import {
  AlertCircle,
  BookOpen,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Eye,
  EyeOff,
  FileText,
  Pencil,
  Plus,
  RotateCcw,
  Star,
  Trash2,
} from 'lucide-react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiClientError, type PaginationMeta } from '@/lib/api-client';
import {
  deleteAdminBook,
  listAdminBooks,
  updateAdminBookStatus,
  type AdminBookSummaryDto,
} from '@/lib/book-client';
import {
  PUBLISH_STATUS_LABELS,
  READING_STATUS_LABELS,
  resolvePostStatusChangeAction,
  type PublishStatus,
  type ReadingStatus,
} from '@/lib/book-schemas';
import { listAdminCategories, type AdminCategoryDto } from '@/lib/category-client';
import { AdminShell } from './AdminShell';
import { BookCover } from './BookCover';
import { ConfirmDialog } from './ConfirmDialog';
import bookStyles from './AdminBook.module.css';
import styles from './AdminShell.module.css';

function renderPublishPill(status: PublishStatus) {
  if (status === 'published') {
    return (
      <span className={`${bookStyles.pill} ${bookStyles.pillPublished}`}>
        <CheckCircle2 size={12} aria-hidden="true" />
        <span>{PUBLISH_STATUS_LABELS[status]}</span>
      </span>
    );
  }
  if (status === 'hidden') {
    return (
      <span className={`${bookStyles.pill} ${bookStyles.pillHidden}`}>
        <EyeOff size={12} aria-hidden="true" />
        <span>{PUBLISH_STATUS_LABELS[status]}</span>
      </span>
    );
  }
  return (
    <span className={`${bookStyles.pill} ${bookStyles.pillDraft}`}>
      <FileText size={12} aria-hidden="true" />
      <span>{PUBLISH_STATUS_LABELS[status]}</span>
    </span>
  );
}

export function AdminBooksList() {
  const searchParams = useSearchParams();
  const initialNotice = searchParams.get('notice');

  const [books, setBooks] = useState<AdminBookSummaryDto[]>([]);
  const [pagination, setPagination] = useState<PaginationMeta | null>(null);
  const [categories, setCategories] = useState<AdminCategoryDto[]>([]);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(() => {
    if (initialNotice === 'created') return 'Đã tạo sách mới ở trạng thái Nháp.';
    if (initialNotice === 'updated') return 'Đã cập nhật thông tin sách thành công.';
    if (initialNotice === 'deleted') return 'Đã xóa vĩnh viễn sách cùng toàn bộ dữ liệu liên quan.';
    return null;
  });

  // Filters & pagination
  const [qInput, setQInput] = useState('');
  const [qApplied, setQApplied] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('');
  const [publishFilter, setPublishFilter] = useState<PublishStatus | ''>('');
  const [readingFilter, setReadingFilter] = useState<ReadingStatus | ''>('');
  const [page, setPage] = useState(1);

  // Confirm dialogs
  const [deleteTarget, setDeleteTarget] = useState<AdminBookSummaryDto | null>(null);
  const [deleting, setDeleting] = useState(false);

  const [hideTarget, setHideTarget] = useState<AdminBookSummaryDto | null>(null);
  const [statusBusyId, setStatusBusyId] = useState<string | null>(null);

  const searchInputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    listAdminCategories()
      .then((cats) => setCategories(cats))
      .catch(() => {
        // Non-blocking: filter dropdown remains usable with "Tất cả thể loại"
      });
  }, []);

  const loadBooks = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await listAdminBooks({
        q: qApplied,
        category: categoryFilter,
        publishStatus: publishFilter,
        readingStatus: readingFilter,
        page,
        pageSize: 12,
      });
      setBooks(res.data);
      setPagination(res.pagination ?? null);
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else {
        setError('Không thể tải danh sách sách. Vui lòng thử lại.');
      }
    } finally {
      setLoading(false);
    }
  }, [qApplied, categoryFilter, publishFilter, readingFilter, page]);

  useEffect(() => {
    loadBooks();
  }, [loadBooks]);

  const hasFilters = Boolean(qApplied || categoryFilter || publishFilter || readingFilter);

  function handleSearchSubmit(e: React.FormEvent) {
    e.preventDefault();
    setPage(1);
    setQApplied(qInput.trim());
  }

  function handleResetFilters() {
    setQInput('');
    setQApplied('');
    setCategoryFilter('');
    setPublishFilter('');
    setReadingFilter('');
    setPage(1);
  }

  async function handleConfirmDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    setActionError(null);
    setNotice(null);
    try {
      await deleteAdminBook(deleteTarget.id);
      const removedTitle = deleteTarget.title;
      setDeleteTarget(null);
      setNotice(`Đã xóa vĩnh viễn sách "${removedTitle}" cùng toàn bộ chương, tủ sách và lịch sử đọc liên quan.`);
      // If deleting the last item on page > 1, step back a page cleanly
      if (books.length === 1 && page > 1) {
        setPage((p) => p - 1);
      } else {
        await loadBooks();
      }
    } catch (err) {
      setDeleteTarget(null);
      if (err instanceof ApiClientError) {
        setActionError(err.message);
      } else {
        setActionError('Không thể xóa sách lúc này. Vui lòng thử lại.');
      }
    } finally {
      setDeleting(false);
    }
  }

  async function handleChangeStatus(book: AdminBookSummaryDto, nextStatus: PublishStatus) {
    setStatusBusyId(book.id);
    setActionError(null);
    setNotice(null);
    try {
      const updated = await updateAdminBookStatus(book.id, nextStatus);
      setHideTarget(null);
      setNotice(`Đã chuyển sách "${book.title}" sang trạng thái ${PUBLISH_STATUS_LABELS[nextStatus]}.`);
      const nextAction = resolvePostStatusChangeAction(
        publishFilter,
        updated.publishStatus,
        books.length,
        page,
      );
      if (nextAction === 'prev-page') {
        setPage((p) => Math.max(1, p - 1));
      } else {
        await loadBooks();
      }
    } catch (err) {
      setHideTarget(null);
      if (err instanceof ApiClientError) {
        setActionError(err.message);
      } else {
        setActionError('Không thể cập nhật trạng thái xuất bản lúc này.');
      }
    } finally {
      setStatusBusyId(null);
    }
  }

  return (
    <AdminShell>
      {() => (
        <section>
          <div className={styles.pageHeader}>
            <div>
              <h1>Quản lý sách</h1>
              <p className={styles.pageSubtitle}>
                Quản trị kho sách, thể loại liên kết, ảnh bìa và trạng thái xuất bản (BR-05, BR-06, BR-16, BR-23).
              </p>
            </div>
            <div className={styles.rowActions}>
              <Link href="/admin/books/import" className={styles.btnSecondary}>Nhập sách từ tệp</Link>
              <Link href="/admin/books/create" className={styles.btnPrimary}>
                <Plus size={16} aria-hidden="true" />
                <span>Thêm sách mới</span>
              </Link>
            </div>
          </div>

          {notice && (
            <div role="status" aria-live="polite" className={`${styles.alert} ${styles.alertSuccess}`}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                <CheckCircle2 size={16} aria-hidden="true" />
                <span>{notice}</span>
              </span>
            </div>
          )}

          {actionError && (
            <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                <AlertCircle size={16} aria-hidden="true" />
                <span>{actionError}</span>
              </span>
            </div>
          )}

          <div className={styles.card}>
            <form onSubmit={handleSearchSubmit} className={bookStyles.filterBar} aria-label="Bộ lọc sách">
              <div className={bookStyles.filterField}>
                <label htmlFor="book-search" className={bookStyles.filterLabel}>
                  Tìm tên sách / tác giả
                </label>
                <div style={{ display: 'flex', gap: '8px' }}>
                  <input
                    ref={searchInputRef}
                    id="book-search"
                    type="search"
                    value={qInput}
                    onChange={(e) => setQInput(e.target.value)}
                    placeholder="VD: Dế Mèn, Tô Hoài…"
                    className={styles.input}
                  />
                  <button type="submit" className={styles.btnSecondary}>
                    Tìm
                  </button>
                </div>
              </div>

              <div className={bookStyles.filterField}>
                <label htmlFor="filter-category" className={bookStyles.filterLabel}>
                  Thể loại
                </label>
                <select
                  id="filter-category"
                  value={categoryFilter}
                  onChange={(e) => {
                    setCategoryFilter(e.target.value);
                    setPage(1);
                  }}
                  className={bookStyles.select}
                >
                  <option value="">Tất cả thể loại</option>
                  {categories.map((c) => (
                    <option key={c.id} value={c.slug}>
                      {c.name} ({c.bookCount})
                    </option>
                  ))}
                </select>
              </div>

              <div className={bookStyles.filterField}>
                <label htmlFor="filter-publish" className={bookStyles.filterLabel}>
                  Xuất bản
                </label>
                <select
                  id="filter-publish"
                  value={publishFilter}
                  onChange={(e) => {
                    setPublishFilter(e.target.value as PublishStatus | '');
                    setPage(1);
                  }}
                  className={bookStyles.select}
                >
                  <option value="">Tất cả trạng thái</option>
                  <option value="draft">Nháp</option>
                  <option value="published">Đã công bố</option>
                  <option value="hidden">Đã ẩn</option>
                </select>
              </div>

              <div className={bookStyles.filterField}>
                <label htmlFor="filter-reading" className={bookStyles.filterLabel}>
                  Tiến độ
                </label>
                <select
                  id="filter-reading"
                  value={readingFilter}
                  onChange={(e) => {
                    setReadingFilter(e.target.value as ReadingStatus | '');
                    setPage(1);
                  }}
                  className={bookStyles.select}
                >
                  <option value="">Tất cả tiến độ</option>
                  <option value="ongoing">Đang ra</option>
                  <option value="completed">Hoàn thành</option>
                  <option value="hiatus">Tạm ngừng</option>
                </select>
              </div>

              {hasFilters && (
                <button
                  type="button"
                  onClick={handleResetFilters}
                  className={styles.btnSecondary}
                >
                  <RotateCcw size={14} aria-hidden="true" />
                  <span>Đặt lại</span>
                </button>
              )}
            </form>

            {pagination && !loading && !error && (
              <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-3)' }}>
                Tổng cộng <strong>{pagination.totalItems}</strong> cuốn sách
                {hasFilters ? ' phù hợp bộ lọc' : ''}
              </p>
            )}

            {loading && (
              <p role="status" className={styles.pageSubtitle}>
                Đang tải danh sách sách…
              </p>
            )}

            {!loading && error && (
              <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
                <span>{error}</span>
                <button type="button" onClick={loadBooks} className={styles.btnDangerOutline}>
                  <RotateCcw size={14} aria-hidden="true" />
                  <span>Thử lại</span>
                </button>
              </div>
            )}

            {!loading && !error && books.length === 0 && (
              <div style={{ paddingBlock: 'var(--space-6)', textAlign: 'center' }}>
                <BookOpen size={32} style={{ color: 'var(--color-muted)', marginBottom: '8px' }} aria-hidden="true" />
                <p style={{ marginBottom: 'var(--space-3)', color: 'var(--color-muted)' }}>
                  {hasFilters
                    ? 'Không tìm thấy cuốn sách nào phù hợp với bộ lọc hiện tại.'
                    : 'Kho thư viện chưa có cuốn sách nào.'}
                </p>
                {hasFilters ? (
                  <button type="button" onClick={handleResetFilters} className={styles.btnSecondary}>
                    <RotateCcw size={14} aria-hidden="true" />
                    <span>Đặt lại bộ lọc</span>
                  </button>
                ) : (
                  <Link href="/admin/books/create" className={styles.btnPrimary}>
                    <Plus size={16} aria-hidden="true" />
                    <span>Thêm sách đầu tiên</span>
                  </Link>
                )}
              </div>
            )}

            {!loading && !error && books.length > 0 && (
              <>
                <div className={styles.tableWrap}>
                  <table className={styles.table}>
                    <thead>
                      <tr>
                        <th>Sách</th>
                        <th>Thể loại</th>
                        <th>Chương</th>
                        <th>Trạng thái</th>
                        <th>Thao tác</th>
                      </tr>
                    </thead>
                    <tbody>
                      {books.map((book) => {
                        const busy = statusBusyId === book.id;
                        return (
                          <tr key={book.id}>
                            <td>
                              <div className={bookStyles.bookCell}>
                                <BookCover
                                  title={book.title}
                                  authorName={book.authorName}
                                  language={book.language}
                                  coverImageUrl={book.coverImageUrl}
                                  variant="thumb"
                                />
                                <div className={bookStyles.bookMeta}>
                                  <span className={bookStyles.bookTitle}>{book.title}</span>
                                  <span style={{ color: 'var(--color-muted)', fontSize: 'var(--text-meta)' }}>
                                    {book.authorName}
                                  </span>
                                  <div className={bookStyles.metaRow}>
                                    <code className={styles.slugCode}>{book.slug}</code>
                                    <span className={`${bookStyles.pill} ${bookStyles.pillLang}`}>
                                      {book.language}
                                    </span>
                                    {book.featured && (
                                      <span className={`${bookStyles.pill} ${bookStyles.pillFeatured}`}>
                                        <Star size={11} aria-hidden="true" />
                                        <span>Nổi bật</span>
                                      </span>
                                    )}
                                  </div>
                                </div>
                              </div>
                            </td>
                            <td>
                              <div className={bookStyles.metaRow}>
                                {book.categories.map((c) => (
                                  <span key={c.id} className={bookStyles.categoryChip}>
                                    {c.name}
                                  </span>
                                ))}
                              </div>
                            </td>
                            <td style={{ whiteSpace: 'nowrap' }}>
                              <span
                                className={`${styles.countBadge} ${
                                  book.publishedChapterCount > 0 ? styles.countBadgeUsed : ''
                                }`}
                              >
                                {book.publishedChapterCount} / {book.totalChapterCount} công bố
                              </span>
                            </td>
                            <td>
                              <div className={bookStyles.metaRow}>
                                {renderPublishPill(book.publishStatus)}
                                <span className={`${bookStyles.pill} ${bookStyles.pillReading}`}>
                                  {READING_STATUS_LABELS[book.readingStatus]}
                                </span>
                              </div>
                            </td>
                            <td>
                              <div className={styles.rowActions}>
                                <Link
                                  href={`/admin/books/${book.id}/chapters`}
                                  className={styles.btnSecondary}
                                >
                                  <FileText size={14} aria-hidden="true" />
                                  <span>Chương</span>
                                </Link>

                                <Link
                                  href={`/admin/books/${book.id}/edit`}
                                  className={styles.btnSecondary}
                                >
                                  <Pencil size={14} aria-hidden="true" />
                                  <span>Sửa</span>
                                </Link>

                                {book.publishStatus === 'published' ? (
                                  <button
                                    type="button"
                                    disabled={busy}
                                    onClick={() => setHideTarget(book)}
                                    className={styles.btnSecondary}
                                  >
                                    <EyeOff size={14} aria-hidden="true" />
                                    <span>Ẩn</span>
                                  </button>
                                ) : (
                                  <button
                                    type="button"
                                    disabled={busy}
                                    onClick={() => handleChangeStatus(book, 'published')}
                                    className={styles.btnSecondary}
                                    title={
                                      book.publishedChapterCount < 1
                                        ? 'Cần ít nhất 1 chương đã công bố (BR-23)'
                                        : 'Công bố sách ra thư viện công khai'
                                    }
                                  >
                                    <Eye size={14} aria-hidden="true" />
                                    <span>Công bố</span>
                                  </button>
                                )}

                                <button
                                  type="button"
                                  onClick={() => setDeleteTarget(book)}
                                  className={styles.btnDangerOutline}
                                >
                                  <Trash2 size={14} aria-hidden="true" />
                                  <span>Xóa</span>
                                </button>
                              </div>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>

                {pagination && pagination.totalPages > 1 && (
                  <nav aria-label="Phân trang sách" className={bookStyles.paginationBar}>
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
          </div>

          {/* Confirm Hide Book Dialog */}
          <ConfirmDialog
            open={hideTarget !== null}
            title="Xác nhận ẩn sách"
            description={
              hideTarget ? (
                <>
                  Bạn có chắc muốn ẩn cuốn sách <strong>{hideTarget.title}</strong>? Toàn bộ các chương của sách sẽ
                  lập tức không hiển thị công khai (BR-23), nhưng dữ liệu vẫn được giữ nguyên để có thể công bố lại sau.
                </>
              ) : null
            }
            confirmLabel="Xác nhận ẩn sách"
            confirmingLabel="Đang ẩn…"
            confirming={hideTarget !== null && statusBusyId === hideTarget.id}
            confirmIcon={<EyeOff size={15} aria-hidden="true" />}
            onCancel={() => setHideTarget(null)}
            onConfirm={() => {
              if (hideTarget) {
                void handleChangeStatus(hideTarget, 'hidden');
              }
            }}
          />

          {/* Confirm Hard Delete Book Dialog (BR-16) */}
          <ConfirmDialog
            open={deleteTarget !== null}
            title="Xác nhận xóa vĩnh viễn sách (BR-16)"
            description={
              deleteTarget ? (
                <>
                  Hành động này sẽ <strong>xóa cứng</strong> cuốn sách <strong>{deleteTarget.title}</strong> cùng{' '}
                  <strong>{deleteTarget.totalChapterCount} chương</strong>, toàn bộ đánh dấu tủ sách, lịch sử đọc và tệp
                  ảnh bìa liên quan. Không thể hoàn tác — nếu chỉ muốn tạm gỡ khỏi thư viện, hãy ưu tiên thao tác{' '}
                  <strong>Ẩn sách</strong>.
                </>
              ) : null
            }
            confirmLabel="Xóa vĩnh viễn"
            confirmingLabel="Đang xóa…"
            confirming={deleting}
            confirmIcon={<Trash2 size={15} aria-hidden="true" />}
            onCancel={() => setDeleteTarget(null)}
            onConfirm={handleConfirmDelete}
            onAfterCloseFocusFallback={() => searchInputRef.current?.focus()}
          />
        </section>
      )}
    </AdminShell>
  );
}
