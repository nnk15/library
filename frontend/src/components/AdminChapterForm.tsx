'use client';

import {
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  Eye,
  EyeOff,
  FileText,
  RotateCcw,
  Save,
  Trash2,
} from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import { ApiClientError } from '@/lib/api-client';
import { getAdminBook, type AdminBookDetailDto } from '@/lib/book-client';
import { PUBLISH_STATUS_LABELS, type PublishStatus } from '@/lib/book-schemas';
import {
  createAdminChapter,
  deleteAdminChapter,
  getAdminChapter,
  listAdminChapters,
  updateAdminChapter,
  updateAdminChapterStatus,
  type AdminChapterDetailDto,
} from '@/lib/chapter-client';
import {
  buildChapterPatchPayload,
  chapterFormSchema,
  MAX_CHAPTER_CONTENT_BYTES,
  slugifyChapterTitle,
  utf8ByteLength,
  type ChapterInitialSnapshot,
} from '@/lib/chapter-schemas';
import { AdminShell } from './AdminShell';
import { ConfirmDialog } from './ConfirmDialog';
import bookStyles from './AdminBook.module.css';
import styles from './AdminShell.module.css';

interface AdminChapterFormProps {
  mode: 'create' | 'edit';
  bookId: string;
  chapterId?: string;
}

export function AdminChapterForm({ mode, bookId, chapterId }: AdminChapterFormProps) {
  const router = useRouter();

  const [book, setBook] = useState<AdminBookDetailDto | null>(null);
  const [chapter, setChapter] = useState<AdminChapterDetailDto | null>(null);
  const [initialSnapshot, setInitialSnapshot] = useState<ChapterInitialSnapshot | null>(null);

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [notFound, setNotFound] = useState(false);

  const [chapterNumber, setChapterNumber] = useState('1');
  const [title, setTitle] = useState('');
  const [chapterSlug, setChapterSlug] = useState('');
  const [content, setContent] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [formSuccess, setFormSuccess] = useState<string | null>(null);
  const [autoHiddenWarning, setAutoHiddenWarning] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string[]>>({});

  const [statusBusy, setStatusBusy] = useState(false);
  const [confirmHideOpen, setConfirmHideOpen] = useState(false);
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    setNotFound(false);
    try {
      if (mode === 'edit' && chapterId) {
        const [b, ch] = await Promise.all([getAdminBook(bookId), getAdminChapter(bookId, chapterId)]);
        setBook(b);
        setChapter(ch);
        setInitialSnapshot({ chapterNumber: ch.chapterNumber, title: ch.title, content: ch.content });
        setChapterNumber(String(ch.chapterNumber));
        setTitle(ch.title);
        setChapterSlug(ch.chapterSlug);
        setContent(ch.content);
      } else {
        const [b, existingChapters] = await Promise.all([
          getAdminBook(bookId),
          listAdminChapters(bookId),
        ]);
        setBook(b);
        const maxNum = existingChapters.reduce((m, c) => Math.max(m, c.chapterNumber), 0);
        setChapterNumber(String(maxNum + 1));
      }
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 404) {
        setNotFound(true);
        setLoadError('Không tìm thấy sách hoặc chương yêu cầu.');
      } else if (err instanceof ApiClientError) {
        setLoadError(err.message);
      } else {
        setLoadError('Không thể tải dữ liệu chương. Vui lòng thử lại.');
      }
    } finally {
      setLoading(false);
    }
  }, [mode, bookId, chapterId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setFormError(null);
    setFormSuccess(null);
    setFieldErrors({});

    const parsed = chapterFormSchema.safeParse({
      chapterNumber,
      title,
      chapterSlug: mode === 'create' ? chapterSlug : '',
      content,
    });
    if (!parsed.success) {
      const flat = parsed.error.flatten().fieldErrors;
      const mapped: Record<string, string[]> = {};
      for (const [k, v] of Object.entries(flat)) {
        if (v && v.length > 0) mapped[k] = v;
      }
      setFieldErrors(mapped);
      setFormError('Vui lòng kiểm tra lại các trường thông tin chương.');
      return;
    }

    setSubmitting(true);
    try {
      if (mode === 'create') {
        await createAdminChapter(bookId, parsed.data);
        router.push(`/admin/books/${bookId}/chapters?notice=created`);
        return;
      }

      if (!chapterId || !initialSnapshot) return;
      const patch = buildChapterPatchPayload(initialSnapshot, parsed.data);
      if (Object.keys(patch).length === 0) {
        setFormSuccess('Không có thay đổi nào cần lưu.');
        setSubmitting(false);
        return;
      }

      const updated = await updateAdminChapter(bookId, chapterId, patch);
      setChapter(updated);
      setInitialSnapshot({
        chapterNumber: updated.chapterNumber,
        title: updated.title,
        content: updated.content,
      });
      setChapterNumber(String(updated.chapterNumber));
      setTitle(updated.title);
      setContent(updated.content);
      setFormSuccess(copy.ui_copy.toasts.chapter_saved);
    } catch (err) {
      if (err instanceof ApiClientError) {
        setFormError(err.message);
        if (err.fields) setFieldErrors(err.fields);
      } else {
        setFormError('Không thể lưu chương do lỗi kết nối. Nội dung bạn nhập vẫn được giữ nguyên.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  async function handleStatusChange(nextStatus: PublishStatus) {
    if (!chapterId) return;
    setStatusBusy(true);
    setFormError(null);
    setFormSuccess(null);
    setAutoHiddenWarning(null);
    try {
      const res = await updateAdminChapterStatus(bookId, chapterId, nextStatus);
      setChapter(res.chapter);
      setConfirmHideOpen(false);
      if (res.bookAutoHidden) {
        setAutoHiddenWarning(copy.ui_copy.toasts.auto_hidden);
      }
      setFormSuccess(`Đã chuyển trạng thái chương sang "${PUBLISH_STATUS_LABELS[nextStatus]}".`);
    } catch (err) {
      setConfirmHideOpen(false);
      setFormError(err instanceof ApiClientError ? err.message : 'Không thể đổi trạng thái chương.');
    } finally {
      setStatusBusy(false);
    }
  }

  async function handleConfirmDelete() {
    if (!chapterId) return;
    setDeleting(true);
    try {
      await deleteAdminChapter(bookId, chapterId);
      router.push(`/admin/books/${bookId}/chapters?notice=deleted`);
    } catch (err) {
      setConfirmDeleteOpen(false);
      setDeleting(false);
      setFormError(err instanceof ApiClientError ? err.message : 'Không thể xóa chương lúc này.');
    }
  }

  const contentBytes = utf8ByteLength(content);
  const contentOverLimit = contentBytes > MAX_CHAPTER_CONTENT_BYTES;
  const slugPreview = slugifyChapterTitle(title);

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
                <Link href={`/admin/books/${book.id}/chapters`}>{book.title}</Link>
              </>
            )}
            <span aria-hidden="true">/</span>
            <span>{mode === 'create' ? 'Thêm chương' : 'Chỉnh sửa chương'}</span>
          </nav>

          <div className={styles.pageHeader}>
            <div>
              <h1>{mode === 'create' ? 'Thêm chương mới' : `Chỉnh sửa Chương ${chapter?.chapterNumber ?? ''}`}</h1>
              <p className={styles.pageSubtitle}>
                Nội dung lưu dạng Plain text UTF-8 thuần phân đoạn bằng dòng trống (chống XSS, tối đa 512 KiB — BR-20).
              </p>
            </div>
            <Link href={`/admin/books/${bookId}/chapters`} className={styles.btnSecondary}>
              <ArrowLeft size={16} aria-hidden="true" />
              <span>Quay lại danh sách chương</span>
            </Link>
          </div>

          {loading ? (
            <div className={styles.card}>
              <p role="status" className={styles.pageSubtitle}>
                Đang tải dữ liệu chương…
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
                <Link href={`/admin/books/${bookId}/chapters`} className={styles.btnSecondary}>
                  Quay lại danh sách chương
                </Link>
              </div>
            </div>
          ) : (
            <div className={bookStyles.editorGrid}>
              <div className={styles.card}>
                {autoHiddenWarning && (
                  <div role="alert" className={bookStyles.warningBox} style={{ marginBottom: 'var(--space-4)' }}>
                    <AlertTriangle size={16} aria-hidden="true" style={{ flexShrink: 0 }} />
                    <span>{autoHiddenWarning}</span>
                  </div>
                )}

                {formError && (
                  <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                      <AlertCircle size={16} aria-hidden="true" />
                      <span>{formError}</span>
                    </span>
                  </div>
                )}

                {formSuccess && (
                  <div role="status" aria-live="polite" className={`${styles.alert} ${styles.alertSuccess}`}>
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                      <CheckCircle2 size={16} aria-hidden="true" />
                      <span>{formSuccess}</span>
                    </span>
                  </div>
                )}

                <form onSubmit={handleSubmit} noValidate className={bookStyles.formFull}>
                  <div className={bookStyles.twoColFields}>
                    <div className={styles.field}>
                      <label htmlFor="ch-number" className={styles.label}>
                        Số thứ tự chương <span aria-hidden="true">*</span>
                      </label>
                      <input
                        id="ch-number"
                        type="number"
                        min={1}
                        required
                        value={chapterNumber}
                        onChange={(e) => setChapterNumber(e.target.value)}
                        aria-invalid={Boolean(fieldErrors.chapterNumber)}
                        className={`${styles.input} ${fieldErrors.chapterNumber ? styles.inputError : ''}`}
                      />
                      <span className={styles.hint}>Duy nhất trong phạm vi cuốn sách (BR-08).</span>
                      {fieldErrors.chapterNumber?.[0] && (
                        <span className={styles.fieldError}>
                          <AlertCircle size={14} aria-hidden="true" />
                          <span>{fieldErrors.chapterNumber[0]}</span>
                        </span>
                      )}
                    </div>

                    <div className={styles.field}>
                      <label htmlFor="ch-slug" className={styles.label}>
                        Slug chương (URL)
                      </label>
                      <input
                        id="ch-slug"
                        type="text"
                        disabled={mode === 'edit'}
                        maxLength={280}
                        value={chapterSlug}
                        onChange={(e) => setChapterSlug(e.target.value)}
                        placeholder={mode === 'create' ? slugPreview || 'chuong-1-khoi-dau' : ''}
                        className={styles.input}
                      />
                      <span className={styles.hint}>
                        {mode === 'edit'
                          ? 'Slug chương được giữ cố định sau khi tạo để không vỡ liên kết (§2.3.1).'
                          : 'Để trống sẽ tự sinh slug từ tiêu đề chương.'}
                      </span>
                      {fieldErrors.chapterSlug?.[0] && (
                        <span className={styles.fieldError}>
                          <AlertCircle size={14} aria-hidden="true" />
                          <span>{fieldErrors.chapterSlug[0]}</span>
                        </span>
                      )}
                    </div>
                  </div>

                  <div className={styles.field}>
                    <label htmlFor="ch-title" className={styles.label}>
                      Tiêu đề chương <span aria-hidden="true">*</span>
                    </label>
                    <input
                      id="ch-title"
                      type="text"
                      required
                      maxLength={255}
                      value={title}
                      onChange={(e) => setTitle(e.target.value)}
                      placeholder="VD: Chương 1: Khởi đầu hành trình"
                      aria-invalid={Boolean(fieldErrors.title)}
                      className={`${styles.input} ${fieldErrors.title ? styles.inputError : ''}`}
                    />
                    {fieldErrors.title?.[0] && (
                      <span className={styles.fieldError}>
                        <AlertCircle size={14} aria-hidden="true" />
                        <span>{fieldErrors.title[0]}</span>
                      </span>
                    )}
                  </div>

                  <div className={styles.field}>
                    <label htmlFor="ch-content" className={styles.label}>
                      Nội dung chương (Plain text)
                    </label>
                    <textarea
                      id="ch-content"
                      value={content}
                      onChange={(e) => setContent(e.target.value)}
                      placeholder="Nhập văn bản thuần, tách đoạn bằng một dòng trống…"
                      aria-invalid={Boolean(fieldErrors.content) || contentOverLimit}
                      className={`${styles.textarea} ${
                        fieldErrors.content || contentOverLimit ? styles.inputError : ''
                      }`}
                      style={{
                        minHeight: '340px',
                        fontFamily: 'var(--font-lora), var(--font-reading)',
                        fontSize: '1rem',
                        lineHeight: 1.75,
                      }}
                    />
                    <span
                      className={contentOverLimit ? styles.fieldError : styles.hint}
                    >
                      {(contentBytes / 1024).toFixed(1)} KiB / 512.0 KiB
                      {contentOverLimit ? ' — Đã vượt giới hạn dung lượng chương!' : ''}
                    </span>
                    {fieldErrors.content?.[0] && (
                      <span className={styles.fieldError}>
                        <AlertCircle size={14} aria-hidden="true" />
                        <span>{fieldErrors.content[0]}</span>
                      </span>
                    )}
                  </div>

                  <div className={styles.formActions}>
                    <button
                      type="submit"
                      disabled={submitting || contentOverLimit}
                      className={styles.btnPrimary}
                    >
                      <Save size={16} aria-hidden="true" />
                      <span>
                        {submitting
                          ? 'Đang lưu…'
                          : mode === 'create'
                            ? 'Tạo chương (Nháp)'
                            : 'Lưu thay đổi'}
                      </span>
                    </button>
                    <Link href={`/admin/books/${bookId}/chapters`} className={styles.btnSecondary}>
                      Hủy
                    </Link>
                  </div>
                </form>
              </div>

              {mode === 'edit' && chapter && (
                <div className={bookStyles.sideColumn}>
                  <div className={styles.card}>
                    <h2 style={{ fontSize: 'var(--text-h3)', marginBottom: 'var(--space-2)' }}>
                      Xuất bản chương
                    </h2>
                    <div className={bookStyles.metaRow} style={{ marginBottom: 'var(--space-3)' }}>
                      <span
                        className={`${bookStyles.pill} ${
                          chapter.publishStatus === 'published'
                            ? bookStyles.pillPublished
                            : chapter.publishStatus === 'hidden'
                              ? bookStyles.pillHidden
                              : bookStyles.pillDraft
                        }`}
                      >
                        {PUBLISH_STATUS_LABELS[chapter.publishStatus]}
                      </span>
                    </div>
                    <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-4)' }}>
                      Công bố lần đầu sẽ cập nhật mốc &ldquo;Mới cập nhật&rdquo; của sách (BR-19). Sửa chính tả hoặc công
                      bố lại chương cũ giữ nguyên thời điểm công bố ban đầu.
                    </p>
                    <div className={styles.rowActions}>
                      {chapter.publishStatus !== 'published' && (
                        <button
                          type="button"
                          disabled={statusBusy}
                          onClick={() => handleStatusChange('published')}
                          className={styles.btnPrimary}
                        >
                          <Eye size={15} aria-hidden="true" />
                          <span>Công bố chương</span>
                        </button>
                      )}
                      {chapter.publishStatus === 'published' && (
                        <button
                          type="button"
                          disabled={statusBusy}
                          onClick={() => setConfirmHideOpen(true)}
                          className={styles.btnSecondary}
                        >
                          <EyeOff size={15} aria-hidden="true" />
                          <span>Ẩn chương</span>
                        </button>
                      )}
                      {chapter.publishStatus === 'hidden' && (
                        <button
                          type="button"
                          disabled={statusBusy}
                          onClick={() => handleStatusChange('draft')}
                          className={styles.btnSecondary}
                        >
                          <FileText size={15} aria-hidden="true" />
                          <span>Chuyển về Nháp</span>
                        </button>
                      )}
                    </div>
                  </div>

                  <div className={`${styles.card} ${bookStyles.dangerCard}`}>
                    <h2 style={{ fontSize: 'var(--text-h3)', color: 'var(--color-danger)', marginBottom: 'var(--space-2)' }}>
                      Xóa chương
                    </h2>
                    <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-4)' }}>
                      Xóa vĩnh viễn chương này. Nếu là chương công khai cuối cùng, sách đang công bố sẽ tự chuyển sang Đã ẩn.
                    </p>
                    <button
                      type="button"
                      onClick={() => setConfirmDeleteOpen(true)}
                      className={styles.btnDangerOutline}
                    >
                      <Trash2 size={15} aria-hidden="true" />
                      <span>Xóa chương này</span>
                    </button>
                  </div>
                </div>
              )}
            </div>
          )}

          <ConfirmDialog
            open={confirmHideOpen}
            title="Xác nhận ẩn chương"
            description="Ẩn chương này sẽ gỡ khỏi giao diện công khai ngay lập tức. Nếu đây là chương công khai cuối cùng, sách sẽ tự chuyển sang trạng thái Đã ẩn (BR-23)."
            confirmLabel="Xác nhận ẩn"
            confirmingLabel="Đang ẩn…"
            confirming={statusBusy}
            confirmIcon={<EyeOff size={15} aria-hidden="true" />}
            onCancel={() => setConfirmHideOpen(false)}
            onConfirm={() => {
              void handleStatusChange('hidden');
            }}
          />

          <ConfirmDialog
            open={confirmDeleteOpen}
            title="Xác nhận xóa chương"
            description="Hành động này không thể hoàn tác. Lịch sử đọc của độc giả vẫn được giữ lại nhưng đặt tham chiếu chương về rỗng (BR-22)."
            confirmLabel="Xóa vĩnh viễn"
            confirmingLabel="Đang xóa…"
            confirming={deleting}
            confirmIcon={<Trash2 size={15} aria-hidden="true" />}
            onCancel={() => setConfirmDeleteOpen(false)}
            onConfirm={handleConfirmDelete}
          />
        </section>
      )}
    </AdminShell>
  );
}
