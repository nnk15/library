'use client';

import {
  AlertCircle,
  AlertTriangle,
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  CheckCircle2,
  Eye,
  EyeOff,
  FileText,
  Pencil,
  Plus,
  RotateCcw,
  Trash2,
} from 'lucide-react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useCallback, useEffect, useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import { ApiClientError } from '@/lib/api-client';
import { getAdminBook, type AdminBookDetailDto } from '@/lib/book-client';
import { PUBLISH_STATUS_LABELS, type PublishStatus } from '@/lib/book-schemas';
import {
  deleteAdminChapter,
  listAdminChapters,
  reorderAdminChapter,
  updateAdminChapterStatus,
  type AdminChapterSummaryDto,
} from '@/lib/chapter-client';
import { AdminShell } from './AdminShell';
import { ConfirmDialog } from './ConfirmDialog';
import bookStyles from './AdminBook.module.css';
import styles from './AdminShell.module.css';

interface AdminChaptersListProps {
  bookId: string;
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  return `${(bytes / 1024).toFixed(1)} KiB`;
}

export function AdminChaptersList({ bookId }: AdminChaptersListProps) {
  const searchParams = useSearchParams();
  const initialNotice = searchParams.get('notice');

  const [book, setBook] = useState<AdminBookDetailDto | null>(null);
  const [chapters, setChapters] = useState<AdminChapterSummaryDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [notFound, setNotFound] = useState(false);

  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(() => {
    if (initialNotice === 'created') return 'Đã tạo chương mới ở trạng thái Nháp.';
    if (initialNotice === 'updated') return copy.ui_copy.toasts.chapter_saved;
    if (initialNotice === 'deleted') return 'Đã xóa chương thành công.';
    return null;
  });
  const [autoHiddenWarning, setAutoHiddenWarning] = useState<string | null>(null);

  const [busyChapterId, setBusyChapterId] = useState<string | null>(null);
  const [hideTarget, setHideTarget] = useState<AdminChapterSummaryDto | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<AdminChapterSummaryDto | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    setNotFound(false);
    try {
      const [bookData, chapterList] = await Promise.all([
        getAdminBook(bookId),
        listAdminChapters(bookId),
      ]);
      setBook(bookData);
      setChapters(chapterList);
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 404) {
        setNotFound(true);
        setLoadError('Không tìm thấy cuốn sách yêu cầu.');
      } else if (err instanceof ApiClientError) {
        setLoadError(err.message);
      } else {
        setLoadError('Không thể tải danh sách chương. Vui lòng thử lại.');
      }
    } finally {
      setLoading(false);
    }
  }, [bookId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  async function handleReorder(chapterId: string, direction: 'up' | 'down') {
    setBusyChapterId(chapterId);
    setActionError(null);
    setNotice(null);
    try {
      const updatedList = await reorderAdminChapter(bookId, chapterId, direction);
      setChapters(updatedList);
      setNotice('Đã cập nhật thứ tự chương (chapter_slug được giữ nguyên).');
    } catch (err) {
      setActionError(err instanceof ApiClientError ? err.message : 'Không thể đổi thứ tự chương.');
    } finally {
      setBusyChapterId(null);
    }
  }

  async function handleStatusChange(chapter: AdminChapterSummaryDto, nextStatus: PublishStatus) {
    setBusyChapterId(chapter.id);
    setActionError(null);
    setNotice(null);
    setAutoHiddenWarning(null);
    try {
      const result = await updateAdminChapterStatus(bookId, chapter.id, nextStatus);
      setHideTarget(null);
      if (result.bookAutoHidden) {
        setAutoHiddenWarning(copy.ui_copy.toasts.auto_hidden);
      }
      setNotice(`Đã chuyển Chương ${chapter.chapterNumber} sang trạng thái ${PUBLISH_STATUS_LABELS[nextStatus]}.`);
      await loadData();
    } catch (err) {
      setHideTarget(null);
      setActionError(err instanceof ApiClientError ? err.message : 'Không thể cập nhật trạng thái chương.');
    } finally {
      setBusyChapterId(null);
    }
  }

  async function handleConfirmDelete() {
    if (!deleteTarget) return;
    const prevBookStatus = book?.publishStatus;
    setBusyChapterId(deleteTarget.id);
    setActionError(null);
    setNotice(null);
    setAutoHiddenWarning(null);
    try {
      await deleteAdminChapter(bookId, deleteTarget.id);
      const removedTitle = deleteTarget.title;
      setDeleteTarget(null);
      const [freshBook, freshChapters] = await Promise.all([
        getAdminBook(bookId),
        listAdminChapters(bookId),
      ]);
      setBook(freshBook);
      setChapters(freshChapters);
      if (prevBookStatus === 'published' && freshBook.publishStatus === 'hidden') {
        setAutoHiddenWarning(copy.ui_copy.toasts.auto_hidden);
      }
      setNotice(`Đã xóa chương "${removedTitle}". Lịch sử đọc của độc giả vẫn được giữ an toàn (BR-22).`);
    } catch (err) {
      setDeleteTarget(null);
      setActionError(err instanceof ApiClientError ? err.message : 'Không thể xóa chương lúc này.');
    } finally {
      setBusyChapterId(null);
    }
  }

  return (
    <AdminShell>
      {() => (
        <section>
          <nav aria-label="Breadcrumb" className={styles.breadcrumb}>
            <Link href="/admin">Quản trị</Link>
            <span aria-hidden="true">/</span>
            <Link href="/admin/books">Quản lý sách</Link>
            {book && (
              <>
                <span aria-hidden="true">/</span>
                <Link href={`/admin/books/${book.id}/edit`}>{book.title}</Link>
              </>
            )}
            <span aria-hidden="true">/</span>
            <span>Chương</span>
          </nav>

          <div className={styles.pageHeader}>
            <div>
              <h1>{book ? `Danh sách chương — ${book.title}` : 'Quản lý chương'}</h1>
              <p className={styles.pageSubtitle}>
                Thêm, chỉnh sửa Plain text (≤ 512 KiB), sắp xếp ↑/↓ giữ nguyên URL slug và kiểm soát xuất bản theo BR-19 &amp; BR-23.
              </p>
            </div>
            <div className={styles.rowActions}>
              <Link href="/admin/books" className={styles.btnSecondary}>
                <ArrowLeft size={16} aria-hidden="true" />
                <span>Danh sách sách</span>
              </Link>
              {book && (
                <Link href={`/admin/books/${book.id}/chapters/create`} className={styles.btnPrimary}>
                  <Plus size={16} aria-hidden="true" />
                  <span>Thêm chương mới</span>
                </Link>
              )}
            </div>
          </div>

          {autoHiddenWarning && (
            <div role="alert" className={bookStyles.warningBox} style={{ marginBottom: 'var(--space-4)' }}>
              <AlertTriangle size={18} aria-hidden="true" style={{ flexShrink: 0 }} />
              <span>{autoHiddenWarning}</span>
            </div>
          )}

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

          {loading ? (
            <div className={styles.card}>
              <p role="status" className={styles.pageSubtitle}>
                Đang tải danh sách chương…
              </p>
            </div>
          ) : loadError ? (
            <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
              <span>{loadError}</span>
              <div className={styles.rowActions}>
                {!notFound && (
                  <button type="button" onClick={loadData} className={styles.btnDangerOutline}>
                    <RotateCcw size={14} aria-hidden="true" />
                    <span>Thử lại</span>
                  </button>
                )}
                <Link href="/admin/books" className={styles.btnSecondary}>
                  Quay lại danh sách sách
                </Link>
              </div>
            </div>
          ) : (
            <div className={styles.card}>
              {book && (
                <div
                  className={bookStyles.metaRow}
                  style={{
                    justifyContent: 'space-between',
                    marginBottom: 'var(--space-4)',
                    paddingBottom: 'var(--space-3)',
                    borderBottom: '1px solid var(--color-border-subtle)',
                  }}
                >
                  <div className={bookStyles.metaRow}>
                    <span className={styles.pageSubtitle}>Trạng thái sách:</span>
                    <span
                      className={`${bookStyles.pill} ${
                        book.publishStatus === 'published'
                          ? bookStyles.pillPublished
                          : book.publishStatus === 'hidden'
                            ? bookStyles.pillHidden
                            : bookStyles.pillDraft
                      }`}
                    >
                      {PUBLISH_STATUS_LABELS[book.publishStatus]}
                    </span>
                    <span className={styles.countBadge}>
                      {book.publishedChapterCount} / {book.totalChapterCount} chương công bố
                    </span>
                  </div>
                  <Link href={`/admin/books/${book.id}/edit`} className={styles.btnSecondary}>
                    Chỉnh sửa thông tin sách
                  </Link>
                </div>
              )}

              {chapters.length === 0 ? (
                <div style={{ paddingBlock: 'var(--space-6)', textAlign: 'center' }}>
                  <FileText size={32} style={{ color: 'var(--color-muted)', marginBottom: '8px' }} aria-hidden="true" />
                  <p style={{ marginBottom: 'var(--space-3)', color: 'var(--color-muted)' }}>
                    Cuốn sách này chưa có chương nào. Hãy thêm chương đầu tiên để chuẩn bị công bố.
                  </p>
                  <Link href={`/admin/books/${bookId}/chapters/create`} className={styles.btnPrimary}>
                    <Plus size={16} aria-hidden="true" />
                    <span>Thêm chương đầu tiên</span>
                  </Link>
                </div>
              ) : (
                <div className={styles.tableWrap}>
                  <table className={styles.table}>
                    <thead>
                      <tr>
                        <th>Thứ tự</th>
                        <th>Tiêu đề &amp; Slug</th>
                        <th>Dung lượng</th>
                        <th>Xuất bản</th>
                        <th>Sắp xếp</th>
                        <th>Thao tác</th>
                      </tr>
                    </thead>
                    <tbody>
                      {chapters.map((ch, idx) => {
                        const busy = busyChapterId === ch.id;
                        return (
                          <tr key={ch.id}>
                            <td style={{ whiteSpace: 'nowrap', fontWeight: 700 }}>
                              Chương {ch.chapterNumber}
                            </td>
                            <td>
                              <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                                <span style={{ fontWeight: 600 }}>{ch.title}</span>
                                <code className={styles.slugCode}>{ch.chapterSlug}</code>
                              </div>
                            </td>
                            <td style={{ whiteSpace: 'nowrap' }}>
                              <span className={styles.pageSubtitle}>{formatBytes(ch.contentBytes)}</span>
                            </td>
                            <td>
                              <span
                                className={`${bookStyles.pill} ${
                                  ch.publishStatus === 'published'
                                    ? bookStyles.pillPublished
                                    : ch.publishStatus === 'hidden'
                                      ? bookStyles.pillHidden
                                      : bookStyles.pillDraft
                                }`}
                              >
                                {PUBLISH_STATUS_LABELS[ch.publishStatus]}
                              </span>
                            </td>
                            <td>
                              <div className={styles.rowActions}>
                                <button
                                  type="button"
                                  disabled={busy || idx === 0}
                                  onClick={() => handleReorder(ch.id, 'up')}
                                  aria-label={`Đưa chương ${ch.chapterNumber} lên trên`}
                                  className={styles.btnSecondary}
                                >
                                  <ArrowUp size={15} aria-hidden="true" />
                                </button>
                                <button
                                  type="button"
                                  disabled={busy || idx === chapters.length - 1}
                                  onClick={() => handleReorder(ch.id, 'down')}
                                  aria-label={`Đưa chương ${ch.chapterNumber} xuống dưới`}
                                  className={styles.btnSecondary}
                                >
                                  <ArrowDown size={15} aria-hidden="true" />
                                </button>
                              </div>
                            </td>
                            <td>
                              <div className={styles.rowActions}>
                                <Link
                                  href={`/admin/books/${bookId}/chapters/${ch.id}/edit`}
                                  className={styles.btnSecondary}
                                >
                                  <Pencil size={14} aria-hidden="true" />
                                  <span>Sửa</span>
                                </Link>

                                {ch.publishStatus === 'published' ? (
                                  <button
                                    type="button"
                                    disabled={busy}
                                    onClick={() => setHideTarget(ch)}
                                    className={styles.btnSecondary}
                                  >
                                    <EyeOff size={14} aria-hidden="true" />
                                    <span>Ẩn</span>
                                  </button>
                                ) : (
                                  <button
                                    type="button"
                                    disabled={busy}
                                    onClick={() => handleStatusChange(ch, 'published')}
                                    className={styles.btnSecondary}
                                  >
                                    <Eye size={14} aria-hidden="true" />
                                    <span>Công bố</span>
                                  </button>
                                )}

                                <button
                                  type="button"
                                  disabled={busy}
                                  onClick={() => setDeleteTarget(ch)}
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
              )}
            </div>
          )}

          <ConfirmDialog
            open={hideTarget !== null}
            title="Xác nhận ẩn chương"
            description={
              hideTarget ? (
                <>
                  Bạn có chắc muốn ẩn <strong>Chương {hideTarget.chapterNumber}: {hideTarget.title}</strong>? Nếu đây là
                  chương công khai cuối cùng của cuốn sách đang công bố, cuốn sách sẽ tự động chuyển sang trạng thái{' '}
                  <strong>Đã ẩn</strong> (BR-23).
                </>
              ) : null
            }
            confirmLabel="Xác nhận ẩn chương"
            confirmingLabel="Đang ẩn…"
            confirming={hideTarget !== null && busyChapterId === hideTarget.id}
            confirmIcon={<EyeOff size={15} aria-hidden="true" />}
            onCancel={() => setHideTarget(null)}
            onConfirm={() => {
              if (hideTarget) void handleStatusChange(hideTarget, 'hidden');
            }}
          />

          <ConfirmDialog
            open={deleteTarget !== null}
            title="Xác nhận xóa chương"
            description={
              deleteTarget ? (
                <>
                  Bạn có chắc muốn xóa vĩnh viễn <strong>Chương {deleteTarget.chapterNumber}: {deleteTarget.title}</strong>?
                  Lịch sử đọc của độc giả sẽ giữ nguyên cuốn sách (đặt tham chiếu chương về rỗng — BR-22). Nếu đây là chương
                  công khai cuối cùng, sách đang công bố sẽ tự động chuyển sang <strong>Đã ẩn</strong> (BR-23).
                </>
              ) : null
            }
            confirmLabel="Xóa chương"
            confirmingLabel="Đang xóa…"
            confirming={deleteTarget !== null && busyChapterId === deleteTarget.id}
            confirmIcon={<Trash2 size={15} aria-hidden="true" />}
            onCancel={() => setDeleteTarget(null)}
            onConfirm={handleConfirmDelete}
          />
        </section>
      )}
    </AdminShell>
  );
}
