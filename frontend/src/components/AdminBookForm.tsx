'use client';

import {
  AlertCircle,
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  Eye,
  EyeOff,
  FileText,
  Image as ImageIcon,
  Link2,
  Loader2,
  RotateCcw,
  Save,
  Search,
  Sparkles,
  Trash2,
  Upload,
} from 'lucide-react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiClientError } from '@/lib/api-client';
import {
  createAdminBook,
  deleteAdminBook,
  deleteAdminBookCover,
  getAdminBook,
  setAdminBookCoverUrl,
  updateAdminBook,
  updateAdminBookStatus,
  uploadAdminBookCover,
  type AdminBookDetailDto,
} from '@/lib/book-client';
import {
  bookFormSchema,
  buildBookPatchPayload,
  PUBLISH_STATUS_LABELS,
  slugifyBookTitle,
  validateCoverFileMeta,
  validateCoverUrl,
  type BookInitialSnapshot,
  type BookLanguage,
  type PublishStatus,
  type ReadingStatus,
} from '@/lib/book-schemas';
import { listAdminCategories, type AdminCategoryDto } from '@/lib/category-client';
import {
  searchOpenLibraryCovers,
  type OpenLibraryCoverCandidate,
} from '@/lib/openlibrary-client';
import { AdminShell } from './AdminShell';
import { BookCover } from './BookCover';
import { ConfirmDialog } from './ConfirmDialog';
import bookStyles from './AdminBook.module.css';
import styles from './AdminShell.module.css';

interface AdminBookFormProps {
  mode: 'create' | 'edit';
  bookId?: string;
}

type CoverTab = 'upload' | 'url' | 'fallback';

function snapshotFromBook(book: AdminBookDetailDto): BookInitialSnapshot {
  return {
    title: book.title,
    slug: book.slug,
    authorName: book.authorName,
    language: book.language,
    description: book.description,
    categoryIds: book.categories.map((c) => c.id),
    readingStatus: book.readingStatus,
    featured: book.featured,
    sourceNote: book.sourceNote,
    licenseInfo: book.licenseInfo,
  };
}

export function AdminBookForm({ mode, bookId }: AdminBookFormProps) {
  const router = useRouter();
  const searchParams = useSearchParams();

  const [categories, setCategories] = useState<AdminCategoryDto[]>([]);
  const [book, setBook] = useState<AdminBookDetailDto | null>(null);
  const [initialSnapshot, setInitialSnapshot] = useState<BookInitialSnapshot | null>(null);

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [notFound, setNotFound] = useState(false);

  // Metadata form fields
  const [title, setTitle] = useState('');
  const [slug, setSlug] = useState('');
  const [authorName, setAuthorName] = useState('');
  const [language, setLanguage] = useState<BookLanguage>('vi');
  const [readingStatus, setReadingStatus] = useState<ReadingStatus>('ongoing');
  const [featured, setFeatured] = useState(false);
  const [description, setDescription] = useState('');
  const [categoryIds, setCategoryIds] = useState<string[]>([]);
  const [sourceNote, setSourceNote] = useState('');
  const [licenseInfo, setLicenseInfo] = useState('');

  // Form feedback
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [formSuccess, setFormSuccess] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string[]>>({});

  // Cover media controls
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [coverTab, setCoverTab] = useState<CoverTab>('upload');
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [localPreviewUrl, setLocalPreviewUrl] = useState<string | null>(null);
  const [coverUrlInput, setCoverUrlInput] = useState('');
  const [coverBusy, setCoverBusy] = useState(false);
  const [coverError, setCoverError] = useState<string | null>(() => {
    if (searchParams.get('notice') === 'cover-upload-failed') {
      return searchParams.get('coverError') || 'Đã tạo sách nhưng tải ảnh bìa thất bại. Vui lòng thử tải lại ảnh khác.';
    }
    return null;
  });
  const [coverSuccess, setCoverSuccess] = useState<string | null>(() => {
    if (searchParams.get('notice') === 'cover-upload-failed') {
      return 'Đã tạo sách mới ở trạng thái Nháp.';
    }
    return null;
  });
  const [brokenPreviewUrl, setBrokenPreviewUrl] = useState<string | null>(null);

  // Open Library cover suggestion state (browser-side CORS fetch — zero server SSRF)
  const olAbortRef = useRef<AbortController | null>(null);
  const [olQuery, setOlQuery] = useState('');
  const [olBusy, setOlBusy] = useState(false);
  const [olError, setOlError] = useState<string | null>(null);
  const [olSearched, setOlSearched] = useState(false);
  const [olCandidates, setOlCandidates] = useState<OpenLibraryCoverCandidate[]>([]);
  const [failedOlCoverIds, setFailedOlCoverIds] = useState<Record<number, true>>({});

  useEffect(() => {
    return () => {
      olAbortRef.current?.abort();
    };
  }, []);

  // Publish status & Danger zone (edit mode)
  const [statusBusy, setStatusBusy] = useState(false);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [statusSuccess, setStatusSuccess] = useState<string | null>(null);
  const [confirmHideOpen, setConfirmHideOpen] = useState(false);
  const [confirmRemoveCoverOpen, setConfirmRemoveCoverOpen] = useState(false);
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
  const [deletingBook, setDeletingBook] = useState(false);

  // Revoke object URL on file change / unmount
  useEffect(() => {
    if (!selectedFile) {
      setLocalPreviewUrl(null);
      return;
    }
    const objUrl = URL.createObjectURL(selectedFile);
    setLocalPreviewUrl(objUrl);
    return () => {
      URL.revokeObjectURL(objUrl);
    };
  }, [selectedFile]);

  const loadInitialData = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    setNotFound(false);
    try {
      if (mode === 'edit' && bookId) {
        const [loadedBook, loadedCategories] = await Promise.all([
          getAdminBook(bookId),
          listAdminCategories(),
        ]);
        setCategories(loadedCategories);
        setBook(loadedBook);
        setInitialSnapshot(snapshotFromBook(loadedBook));
        setTitle(loadedBook.title);
        setSlug(loadedBook.slug);
        setAuthorName(loadedBook.authorName);
        setLanguage(loadedBook.language);
        setReadingStatus(loadedBook.readingStatus);
        setFeatured(loadedBook.featured);
        setDescription(loadedBook.description);
        setCategoryIds(loadedBook.categories.map((c) => c.id));
        setSourceNote(loadedBook.sourceNote ?? '');
        setLicenseInfo(loadedBook.licenseInfo ?? '');
        if (loadedBook.coverSource === 'external_url' && loadedBook.coverImageUrl) {
          setCoverUrlInput(loadedBook.coverImageUrl);
          setCoverTab('url');
        } else if (loadedBook.coverSource === 'none') {
          setCoverTab('upload');
        }
      } else {
        const loadedCategories = await listAdminCategories();
        setCategories(loadedCategories);
      }
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 404) {
        setNotFound(true);
        setLoadError('Không tìm thấy cuốn sách cần chỉnh sửa.');
      } else if (err instanceof ApiClientError) {
        setLoadError(err.message);
      } else {
        setLoadError('Không thể tải dữ liệu biểu mẫu. Vui lòng thử lại.');
      }
    } finally {
      setLoading(false);
    }
  }, [mode, bookId]);

  useEffect(() => {
    loadInitialData();
  }, [loadInitialData]);

  function toggleCategory(id: string) {
    setCategoryIds((prev) => (prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]));
  }

  function handleSelectFile(e: React.ChangeEvent<HTMLInputElement>) {
    setCoverError(null);
    setCoverSuccess(null);
    const file = e.target.files?.[0] ?? null;
    if (!file) {
      setSelectedFile(null);
      return;
    }
    const validation = validateCoverFileMeta(file);
    if (!validation.ok) {
      setSelectedFile(null);
      setCoverError(validation.error);
      e.target.value = '';
      return;
    }
    setSelectedFile(file);
  }

  async function handleSubmitMetadata(e: React.FormEvent) {
    e.preventDefault();
    setFormError(null);
    setFormSuccess(null);
    setFieldErrors({});

    const parsed = bookFormSchema.safeParse({
      title,
      slug,
      authorName,
      language,
      description,
      categoryIds,
      readingStatus,
      featured,
      sourceNote,
      licenseInfo,
    });

    if (!parsed.success) {
      const flat = parsed.error.flatten().fieldErrors;
      const mapped: Record<string, string[]> = {};
      for (const [key, msgs] of Object.entries(flat)) {
        if (msgs && msgs.length > 0) mapped[key] = msgs;
      }
      setFieldErrors(mapped);
      setFormError('Vui lòng kiểm tra lại các trường thông tin được đánh dấu lỗi.');
      return;
    }

    // Create mode: validate chosen cover URL before creating book
    let initialCoverUrl: string | undefined;
    if (mode === 'create' && coverTab === 'url' && coverUrlInput.trim()) {
      const urlCheck = validateCoverUrl(coverUrlInput);
      if (!urlCheck.ok) {
        setCoverError(urlCheck.error);
        setFormError(urlCheck.error);
        return;
      }
      initialCoverUrl = urlCheck.url;
    }

    setSubmitting(true);
    try {
      if (mode === 'create') {
        const created = await createAdminBook({
          ...parsed.data,
          coverImageUrl: initialCoverUrl,
        });

        // If Admin also selected a cover image file, upload immediately after book creation
        if (coverTab === 'upload' && selectedFile) {
          try {
            await uploadAdminBookCover(created.id, selectedFile);
          } catch (uploadErr) {
            const msg =
              uploadErr instanceof ApiClientError
                ? uploadErr.message
                : 'Không thể tải ảnh bìa lên máy chủ.';
            router.replace(
              `/admin/books/${created.id}/edit?notice=cover-upload-failed&coverError=${encodeURIComponent(msg)}`,
            );
            return;
          }
        }

        router.push('/admin/books?notice=created');
        return;
      }

      if (!bookId || !initialSnapshot) return;
      const patch = buildBookPatchPayload(initialSnapshot, parsed.data);
      if (Object.keys(patch).length === 0) {
        setFormSuccess('Không có thay đổi thông tin nào cần lưu.');
        setSubmitting(false);
        return;
      }

      const updated = await updateAdminBook(bookId, patch);
      setBook(updated);
      setInitialSnapshot(snapshotFromBook(updated));
      setTitle(updated.title);
      setSlug(updated.slug);
      setAuthorName(updated.authorName);
      setLanguage(updated.language);
      setReadingStatus(updated.readingStatus);
      setFeatured(updated.featured);
      setDescription(updated.description);
      setCategoryIds(updated.categories.map((c) => c.id));
      setSourceNote(updated.sourceNote ?? '');
      setLicenseInfo(updated.licenseInfo ?? '');
      setFormSuccess('Đã lưu thay đổi thông tin sách thành công.');
    } catch (err) {
      if (err instanceof ApiClientError) {
        setFormError(err.message);
        if (err.fields) setFieldErrors(err.fields);
      } else {
        setFormError('Không thể lưu sách do lỗi kết nối. Dữ liệu đã nhập vẫn được giữ nguyên.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  async function handleUploadCoverInEdit() {
    if (!bookId || !selectedFile) {
      setCoverError('Vui lòng chọn tệp ảnh bìa (JPEG, PNG hoặc WebP ≤ 2 MB) trước khi tải lên.');
      return;
    }
    setCoverBusy(true);
    setCoverError(null);
    setCoverSuccess(null);
    setBrokenPreviewUrl(null);
    try {
      const updated = await uploadAdminBookCover(bookId, selectedFile);
      setBook(updated);
      setSelectedFile(null);
      if (fileInputRef.current) fileInputRef.current.value = '';
      setCoverSuccess('Đã xử lý sạch metadata và cập nhật ảnh bìa thành công.');
    } catch (err) {
      if (err instanceof ApiClientError) {
        setCoverError(err.message);
      } else {
        setCoverError('Không thể tải ảnh bìa lên máy chủ. Vui lòng thử lại.');
      }
    } finally {
      setCoverBusy(false);
    }
  }

  async function handleSaveCoverUrlInEdit() {
    if (!bookId) return;
    setCoverError(null);
    setCoverSuccess(null);
    const check = validateCoverUrl(coverUrlInput);
    if (!check.ok) {
      setCoverError(check.error);
      return;
    }
    setCoverBusy(true);
    setBrokenPreviewUrl(null);
    try {
      const updated = await setAdminBookCoverUrl(bookId, check.url);
      setBook(updated);
      setCoverUrlInput(updated.coverImageUrl ?? check.url);
      setCoverSuccess('Đã cập nhật URL ảnh bìa HTTPS thành công.');
    } catch (err) {
      if (err instanceof ApiClientError) {
        setCoverError(err.message);
      } else {
        setCoverError('Không thể lưu URL ảnh bìa lúc này.');
      }
    } finally {
      setCoverBusy(false);
    }
  }

  async function handleSearchOpenLibrary() {
    const customQuery = olQuery.trim();
    const fallbackTitle = title.trim();
    const fallbackAuthor = authorName.trim();

    if (!customQuery && !fallbackTitle && !fallbackAuthor) {
      setOlError('Vui lòng nhập tên sách hoặc từ khóa để tìm ảnh bìa trên Open Library.');
      return;
    }

    olAbortRef.current?.abort();
    const controller = new AbortController();
    olAbortRef.current = controller;

    setOlBusy(true);
    setOlError(null);
    setOlSearched(true);
    setFailedOlCoverIds({});

    try {
      const items = await searchOpenLibraryCovers({
        query: customQuery || undefined,
        title: customQuery ? undefined : fallbackTitle,
        author: customQuery ? undefined : fallbackAuthor,
        limit: 12,
        signal: controller.signal,
      });
      if (!controller.signal.aborted) {
        setOlCandidates(items);
      }
    } catch (err) {
      if (controller.signal.aborted) return;
      setOlCandidates([]);
      setOlError(
        err instanceof Error
          ? `Không thể tra cứu Open Library: ${err.message}`
          : 'Không thể kết nối tới Open Library lúc này. Vui lòng thử lại.',
      );
    } finally {
      if (!controller.signal.aborted) {
        setOlBusy(false);
      }
    }
  }

  function handleSelectOpenLibraryCover(candidate: OpenLibraryCoverCandidate) {
    setCoverUrlInput(candidate.coverUrl);
    setBrokenPreviewUrl(null);
    setCoverError(null);
    setCoverSuccess(
      mode === 'edit'
        ? `Đã chọn bìa "${candidate.title}" từ Open Library — bấm "Lưu URL ảnh bìa" để áp dụng.`
        : `Đã chọn bìa "${candidate.title}" từ Open Library — ảnh sẽ được lưu khi tạo sách.`,
    );
  }

  async function handleConfirmRemoveCover() {
    if (!bookId) return;
    setCoverBusy(true);
    setCoverError(null);
    setCoverSuccess(null);
    try {
      await deleteAdminBookCover(bookId);
      setBook((prev) => (prev ? { ...prev, coverImageUrl: null, coverSource: 'none' } : prev));
      setSelectedFile(null);
      if (fileInputRef.current) fileInputRef.current.value = '';
      setCoverUrlInput('');
      setBrokenPreviewUrl(null);
      setConfirmRemoveCoverOpen(false);
      setCoverSuccess('Đã gỡ ảnh bìa — sách đang sử dụng bìa chữ mặc định 2:3.');
    } catch (err) {
      setConfirmRemoveCoverOpen(false);
      if (err instanceof ApiClientError) {
        setCoverError(err.message);
      } else {
        setCoverError('Không thể gỡ ảnh bìa lúc này.');
      }
    } finally {
      setCoverBusy(false);
    }
  }

  async function handleChangePublishStatus(nextStatus: PublishStatus) {
    if (!bookId) return;
    setStatusBusy(true);
    setStatusError(null);
    setStatusSuccess(null);
    try {
      const updated = await updateAdminBookStatus(bookId, nextStatus);
      setBook(updated);
      setConfirmHideOpen(false);
      setStatusSuccess(`Đã chuyển trạng thái xuất bản sang "${PUBLISH_STATUS_LABELS[nextStatus]}".`);
    } catch (err) {
      setConfirmHideOpen(false);
      if (err instanceof ApiClientError) {
        setStatusError(err.message);
      } else {
        setStatusError('Không thể đổi trạng thái xuất bản lúc này.');
      }
    } finally {
      setStatusBusy(false);
    }
  }

  async function handleConfirmDeleteBook() {
    if (!bookId) return;
    setDeletingBook(true);
    try {
      await deleteAdminBook(bookId);
      router.push('/admin/books?notice=deleted');
    } catch (err) {
      setConfirmDeleteOpen(false);
      setDeletingBook(false);
      setFormError(err instanceof ApiClientError ? err.message : 'Không thể xóa sách lúc này.');
    }
  }

  const autoSlugPreview = slugifyBookTitle(title);

  // Live preview URL logic for 2:3 BookCover
  let previewCoverUrl: string | null = null;
  if (mode === 'create') {
    if (coverTab === 'upload') {
      previewCoverUrl = localPreviewUrl;
    } else if (coverTab === 'url') {
      const check = validateCoverUrl(coverUrlInput);
      previewCoverUrl = check.ok ? check.url : null;
    } else {
      previewCoverUrl = null;
    }
  } else {
    if (coverTab === 'upload' && localPreviewUrl) {
      previewCoverUrl = localPreviewUrl;
    } else if (coverTab === 'url' && coverUrlInput.trim()) {
      const check = validateCoverUrl(coverUrlInput);
      previewCoverUrl = check.ok ? check.url : book?.coverImageUrl ?? null;
    } else if (coverTab === 'fallback') {
      previewCoverUrl = null;
    } else {
      previewCoverUrl = book?.coverImageUrl ?? null;
    }
  }

  const coverSourceLabel =
    book?.coverSource === 'uploaded'
      ? 'Ảnh đã tải lên & xử lý sạch'
      : book?.coverSource === 'external_url'
        ? 'URL ảnh ngoài (HTTPS)'
        : 'Bìa chữ mặc định (2:3)';

  return (
    <AdminShell>
      {() => (
        <section>
          <nav aria-label="Breadcrumb" className={styles.breadcrumb}>
            <Link href="/admin">Quản trị</Link>
            <span aria-hidden="true">/</span>
            <Link href="/admin/books">Quản lý sách</Link>
            <span aria-hidden="true">/</span>
            <span>{mode === 'create' ? 'Thêm mới' : 'Chỉnh sửa'}</span>
          </nav>

          <div className={styles.pageHeader}>
            <div>
              <h1>{mode === 'create' ? 'Thêm sách mới' : 'Chỉnh sửa sách'}</h1>
              <p className={styles.pageSubtitle}>
                {mode === 'create'
                  ? 'Sách mới luôn được lưu ở trạng thái Nháp (BR-07). Chỉ công bố sau khi có ít nhất 1 chương công bố (BR-23).'
                  : 'Cập nhật thông tin metadata (không làm thay đổi thời điểm chương mới nhất — BR-19), ảnh bìa và trạng thái xuất bản.'}
              </p>
            </div>
            <div className={styles.rowActions}>
              {mode === 'edit' && bookId && (
                <Link href={`/admin/books/${bookId}/chapters`} className={styles.btnPrimary}>
                  <FileText size={16} aria-hidden="true" />
                  <span>Quản lý chương</span>
                </Link>
              )}
              <Link href="/admin/books" className={styles.btnSecondary}>
                <ArrowLeft size={16} aria-hidden="true" />
                <span>Quay lại danh sách</span>
              </Link>
            </div>
          </div>

          {loading ? (
            <div className={styles.card}>
              <p role="status" className={styles.pageSubtitle}>
                Đang tải dữ liệu sách…
              </p>
            </div>
          ) : loadError ? (
            <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                <AlertCircle size={16} aria-hidden="true" />
                <span>{loadError}</span>
              </span>
              <div className={styles.rowActions}>
                {!notFound && (
                  <button type="button" onClick={loadInitialData} className={styles.btnDangerOutline}>
                    <RotateCcw size={14} aria-hidden="true" />
                    <span>Thử lại</span>
                  </button>
                )}
                <Link href="/admin/books" className={styles.btnSecondary}>
                  Quay lại danh sách
                </Link>
              </div>
            </div>
          ) : (
            <div className={bookStyles.editorGrid}>
              {/* Left Column: Metadata Form */}
              <div className={styles.card}>
                <h2 style={{ fontSize: 'var(--text-h3)', marginBottom: 'var(--space-4)' }}>
                  Thông tin tác phẩm
                </h2>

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

                <form onSubmit={handleSubmitMetadata} noValidate className={bookStyles.formFull}>
                  <div className={styles.field}>
                    <label htmlFor="book-title" className={styles.label}>
                      Tên sách <span aria-hidden="true">*</span>
                    </label>
                    <input
                      id="book-title"
                      type="text"
                      required
                      maxLength={255}
                      value={title}
                      onChange={(e) => setTitle(e.target.value)}
                      placeholder="VD: Dế Mèn Phiêu Lưu Ký"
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

                  <div className={bookStyles.twoColFields}>
                    <div className={styles.field}>
                      <label htmlFor="book-slug" className={styles.label}>
                        Định danh URL (Slug)
                      </label>
                      <input
                        id="book-slug"
                        type="text"
                        maxLength={280}
                        value={slug}
                        onChange={(e) => setSlug(e.target.value)}
                        placeholder={mode === 'create' ? autoSlugPreview || 'de-men-phieu-luu-ky' : ''}
                        aria-invalid={Boolean(fieldErrors.slug)}
                        className={`${styles.input} ${fieldErrors.slug ? styles.inputError : ''}`}
                      />
                      <span className={styles.hint}>
                        {mode === 'create'
                          ? 'Để trống sẽ tự sinh slug không dấu (tự thêm -2, -3 nếu trùng).'
                          : 'Giữ nguyên slug cũ nếu để trống để không làm hỏng liên kết (§2.3.1).'}
                      </span>
                      {fieldErrors.slug?.[0] && (
                        <span className={styles.fieldError}>
                          <AlertCircle size={14} aria-hidden="true" />
                          <span>{fieldErrors.slug[0]}</span>
                        </span>
                      )}
                    </div>

                    <div className={styles.field}>
                      <label htmlFor="book-author" className={styles.label}>
                        Tác giả
                      </label>
                      <input
                        id="book-author"
                        type="text"
                        maxLength={150}
                        value={authorName}
                        onChange={(e) => setAuthorName(e.target.value)}
                        placeholder="Khuyết danh"
                        aria-invalid={Boolean(fieldErrors.authorName)}
                        className={`${styles.input} ${fieldErrors.authorName ? styles.inputError : ''}`}
                      />
                      <span className={styles.hint}>Bỏ trống sẽ tự đặt thành &ldquo;Khuyết danh&rdquo; (BR-06).</span>
                      {fieldErrors.authorName?.[0] && (
                        <span className={styles.fieldError}>
                          <AlertCircle size={14} aria-hidden="true" />
                          <span>{fieldErrors.authorName[0]}</span>
                        </span>
                      )}
                    </div>
                  </div>

                  <div className={bookStyles.twoColFields}>
                    <div className={styles.field}>
                      <label htmlFor="book-language" className={styles.label}>
                        Ngôn ngữ <span aria-hidden="true">*</span>
                      </label>
                      <select
                        id="book-language"
                        value={language}
                        onChange={(e) => setLanguage(e.target.value as BookLanguage)}
                        className={bookStyles.select}
                      >
                        <option value="vi">Tiếng Việt (VI)</option>
                        <option value="en">Tiếng Anh (EN)</option>
                      </select>
                    </div>

                    <div className={styles.field}>
                      <label htmlFor="book-reading-status" className={styles.label}>
                        Tiến độ nội dung <span aria-hidden="true">*</span>
                      </label>
                      <select
                        id="book-reading-status"
                        value={readingStatus}
                        onChange={(e) => setReadingStatus(e.target.value as ReadingStatus)}
                        className={bookStyles.select}
                      >
                        <option value="ongoing">Đang ra (Ongoing)</option>
                        <option value="completed">Hoàn thành (Completed)</option>
                        <option value="hiatus">Tạm ngừng (Hiatus)</option>
                      </select>
                    </div>
                  </div>

                  <div className={styles.field}>
                    <span className={styles.label}>
                      Thể loại <span aria-hidden="true">*</span> ({categoryIds.length} đã chọn)
                    </span>
                    {categories.length === 0 ? (
                      <div className={bookStyles.warningBox}>
                        <AlertTriangle size={16} aria-hidden="true" style={{ flexShrink: 0 }} />
                        <span>
                          Chưa có thể loại nào. Vui lòng{' '}
                          <Link href="/admin/categories/create" style={{ fontWeight: 600 }}>
                            tạo ít nhất 1 thể loại
                          </Link>{' '}
                          trước khi thêm sách.
                        </span>
                      </div>
                    ) : (
                      <div
                        role="group"
                        aria-label="Chọn thể loại cho sách"
                        className={`${bookStyles.categoryGrid} ${
                          fieldErrors.categoryIds ? bookStyles.categoryGridError : ''
                        }`}
                      >
                        {categories.map((cat) => (
                          <label key={cat.id} className={bookStyles.checkboxOption}>
                            <input
                              type="checkbox"
                              checked={categoryIds.includes(cat.id)}
                              onChange={() => toggleCategory(cat.id)}
                            />
                            <span>{cat.name}</span>
                          </label>
                        ))}
                      </div>
                    )}
                    {fieldErrors.categoryIds?.[0] && (
                      <span className={styles.fieldError}>
                        <AlertCircle size={14} aria-hidden="true" />
                        <span>{fieldErrors.categoryIds[0]}</span>
                      </span>
                    )}
                  </div>

                  <div className={styles.field}>
                    <label className={bookStyles.checkboxOption} style={{ paddingInline: 0 }}>
                      <input
                        type="checkbox"
                        checked={featured}
                        onChange={(e) => setFeatured(e.target.checked)}
                      />
                      <span>
                        <strong>Đánh dấu sách nổi bật</strong> (hiển thị ở mục Sách nổi bật trên Trang chủ khi đã công bố)
                      </span>
                    </label>
                  </div>

                  <div className={styles.field}>
                    <label htmlFor="book-description" className={styles.label}>
                      Mô tả ngắn <span aria-hidden="true">*</span>
                    </label>
                    <textarea
                      id="book-description"
                      required
                      maxLength={5000}
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                      placeholder="Giới thiệu nội dung, bối cảnh và giá trị của tác phẩm…"
                      aria-invalid={Boolean(fieldErrors.description)}
                      className={`${styles.textarea} ${fieldErrors.description ? styles.inputError : ''}`}
                    />
                    <span className={styles.hint}>{description.length} / 5000 ký tự</span>
                    {fieldErrors.description?.[0] && (
                      <span className={styles.fieldError}>
                        <AlertCircle size={14} aria-hidden="true" />
                        <span>{fieldErrors.description[0]}</span>
                      </span>
                    )}
                  </div>

                  <div className={bookStyles.twoColFields}>
                    <div className={styles.field}>
                      <label htmlFor="book-source-note" className={styles.label}>
                        Ghi chú nguồn (tùy chọn)
                      </label>
                      <textarea
                        id="book-source-note"
                        maxLength={1000}
                        value={sourceNote}
                        onChange={(e) => setSourceNote(e.target.value)}
                        placeholder="VD: Project Gutenberg / Tự biên soạn…"
                        className={styles.textarea}
                        style={{ minHeight: '84px' }}
                      />
                      {fieldErrors.sourceNote?.[0] && (
                        <span className={styles.fieldError}>
                          <AlertCircle size={14} aria-hidden="true" />
                          <span>{fieldErrors.sourceNote[0]}</span>
                        </span>
                      )}
                    </div>

                    <div className={styles.field}>
                      <label htmlFor="book-license-info" className={styles.label}>
                        Thông tin giấy phép (tùy chọn)
                      </label>
                      <textarea
                        id="book-license-info"
                        maxLength={1000}
                        value={licenseInfo}
                        onChange={(e) => setLicenseInfo(e.target.value)}
                        placeholder="VD: Public Domain / CC0 1.0"
                        className={styles.textarea}
                        style={{ minHeight: '84px' }}
                      />
                      {fieldErrors.licenseInfo?.[0] && (
                        <span className={styles.fieldError}>
                          <AlertCircle size={14} aria-hidden="true" />
                          <span>{fieldErrors.licenseInfo[0]}</span>
                        </span>
                      )}
                    </div>
                  </div>

                  <div className={styles.formActions}>
                    <button
                      type="submit"
                      disabled={submitting || categories.length === 0}
                      className={styles.btnPrimary}
                    >
                      <Save size={16} aria-hidden="true" />
                      <span>
                        {submitting
                          ? 'Đang lưu…'
                          : mode === 'create'
                            ? 'Tạo sách (Nháp)'
                            : 'Lưu thay đổi'}
                      </span>
                    </button>
                    <Link href="/admin/books" className={styles.btnSecondary}>
                      Hủy
                    </Link>
                  </div>
                </form>
              </div>

              {/* Right Column: Cover Media + Publish Status + Danger Zone */}
              <div className={bookStyles.sideColumn}>
                {/* Cover Media Card (FR-11, BR-20) */}
                <div className={styles.card}>
                  <h2 style={{ fontSize: 'var(--text-h3)', marginBottom: 'var(--space-2)' }}>
                    Ảnh bìa sách (2:3)
                  </h2>
                  {mode === 'edit' && book && (
                    <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-3)' }}>
                      Nguồn hiện tại: <strong>{coverSourceLabel}</strong>
                    </p>
                  )}

                  <div className={bookStyles.coverPreviewBox}>
                    <BookCover
                      title={title || book?.title || 'Tiêu đề sách'}
                      authorName={authorName || book?.authorName || 'Khuyết danh'}
                      language={language}
                      coverImageUrl={previewCoverUrl}
                      variant="preview"
                      onImageError={(url) => setBrokenPreviewUrl(url)}
                    />
                    <span className={styles.hint}>
                      Xem trước tỷ lệ 2:3 — tự chuyển bìa chữ văn học khi thiếu hoặc lỗi ảnh (EX-18).
                    </span>
                  </div>

                  {brokenPreviewUrl && previewCoverUrl === brokenPreviewUrl && (
                    <div className={bookStyles.warningBox} style={{ marginBottom: 'var(--space-3)' }}>
                      <AlertTriangle size={16} aria-hidden="true" style={{ flexShrink: 0 }} />
                      <span>
                        Trình duyệt không tải được ảnh từ URL này. Độc giả sẽ thấy bìa chữ mặc định 2:3 cho tới khi URL
                        hợp lệ.
                      </span>
                    </div>
                  )}

                  {coverError && (
                    <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
                      <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                        <AlertCircle size={16} aria-hidden="true" />
                        <span>{coverError}</span>
                      </span>
                    </div>
                  )}

                  {coverSuccess && (
                    <div role="status" aria-live="polite" className={`${styles.alert} ${styles.alertSuccess}`}>
                      <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                        <CheckCircle2 size={16} aria-hidden="true" />
                        <span>{coverSuccess}</span>
                      </span>
                    </div>
                  )}

                  <div className={bookStyles.tabRow} role="tablist" aria-label="Phương thức ảnh bìa">
                    <button
                      type="button"
                      role="tab"
                      aria-selected={coverTab === 'upload'}
                      onClick={() => {
                        setCoverTab('upload');
                        setCoverError(null);
                      }}
                      className={`${bookStyles.tabBtn} ${coverTab === 'upload' ? bookStyles.tabBtnActive : ''}`}
                    >
                      <Upload size={14} aria-hidden="true" />
                      <span>Tải ảnh lên</span>
                    </button>
                    <button
                      type="button"
                      role="tab"
                      aria-selected={coverTab === 'url'}
                      onClick={() => {
                        setCoverTab('url');
                        setCoverError(null);
                      }}
                      className={`${bookStyles.tabBtn} ${coverTab === 'url' ? bookStyles.tabBtnActive : ''}`}
                    >
                      <Link2 size={14} aria-hidden="true" />
                      <span>URL HTTPS</span>
                    </button>
                    <button
                      type="button"
                      role="tab"
                      aria-selected={coverTab === 'fallback'}
                      onClick={() => {
                        setCoverTab('fallback');
                        setCoverError(null);
                      }}
                      className={`${bookStyles.tabBtn} ${coverTab === 'fallback' ? bookStyles.tabBtnActive : ''}`}
                    >
                      <ImageIcon size={14} aria-hidden="true" />
                      <span>Bìa mặc định</span>
                    </button>
                  </div>

                  {coverTab === 'upload' && (
                    <div className={styles.field}>
                      <label htmlFor="cover-file-input" className={styles.label}>
                        Chọn tệp ảnh (JPEG, PNG, WebP ≤ 2 MB, ≤ 12 MP)
                      </label>
                      <input
                        ref={fileInputRef}
                        id="cover-file-input"
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        onChange={handleSelectFile}
                        className={bookStyles.fileInput}
                      />
                      <span className={styles.hint}>
                        Máy chủ tự kiểm tra magic bytes, giải mã thực và mã hóa lại thành JPEG/PNG sạch metadata.
                        {mode === 'create' ? ' Ảnh sẽ được tải lên ngay sau khi tạo sách.' : ''}
                      </span>
                      {mode === 'edit' && (
                        <div className={styles.formActions}>
                          <button
                            type="button"
                            disabled={coverBusy || !selectedFile}
                            onClick={handleUploadCoverInEdit}
                            className={styles.btnPrimary}
                          >
                            <Upload size={15} aria-hidden="true" />
                            <span>{coverBusy ? 'Đang tải ảnh…' : 'Cập nhật ảnh tải lên'}</span>
                          </button>
                        </div>
                      )}
                    </div>
                  )}

                  {coverTab === 'url' && (
                    <div className={styles.field}>
                      <label htmlFor="cover-url-input" className={styles.label}>
                        Đường dẫn ảnh HTTPS
                      </label>
                      <input
                        id="cover-url-input"
                        type="url"
                        value={coverUrlInput}
                        onChange={(e) => {
                          setCoverUrlInput(e.target.value);
                          setBrokenPreviewUrl(null);
                        }}
                        placeholder="https://images.example.com/book-cover.jpg"
                        className={styles.input}
                      />
                      <span className={styles.hint}>
                        Chỉ nhận liên kết https:// hiển thị trực tiếp phía trình duyệt (máy chủ không tải URL ngoài — chống SSRF).
                      </span>
                      {mode === 'edit' && (
                        <div className={styles.formActions}>
                          <button
                            type="button"
                            disabled={coverBusy || !coverUrlInput.trim()}
                            onClick={handleSaveCoverUrlInEdit}
                            className={styles.btnPrimary}
                          >
                            <Link2 size={15} aria-hidden="true" />
                            <span>{coverBusy ? 'Đang lưu URL…' : 'Lưu URL ảnh bìa'}</span>
                          </button>
                        </div>
                      )}

                      <div className={bookStyles.olBox}>
                        <div className={bookStyles.olHeader}>
                          <span className={bookStyles.olTitle}>
                            <Sparkles size={14} aria-hidden="true" />
                            <span>Gợi ý ảnh bìa từ Open Library</span>
                          </span>
                          <span className={styles.hint}>
                            Để trống ô tìm kiếm để tự dùng tên sách & tác giả hiện tại, hoặc nhập từ khóa tiếng Anh/ISBN.
                          </span>
                        </div>

                        <div className={bookStyles.olSearchRow}>
                          <input
                            type="search"
                            aria-label="Từ khóa tìm ảnh bìa Open Library"
                            value={olQuery}
                            onChange={(e) => setOlQuery(e.target.value)}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter') {
                                e.preventDefault();
                                void handleSearchOpenLibrary();
                              }
                            }}
                            placeholder={
                              title.trim()
                                ? `Mặc định: ${title.trim()}${authorName.trim() ? ` — ${authorName.trim()}` : ''}`
                                : 'Nhập tên sách hoặc tác giả…'
                            }
                            className={`${styles.input} ${bookStyles.olSearchInput}`}
                          />
                          <button
                            type="button"
                            disabled={olBusy}
                            onClick={() => void handleSearchOpenLibrary()}
                            className={styles.btnSecondary}
                          >
                            {olBusy ? (
                              <Loader2 size={14} aria-hidden="true" />
                            ) : (
                              <Search size={14} aria-hidden="true" />
                            )}
                            <span>{olBusy ? 'Đang tìm…' : 'Tìm bìa'}</span>
                          </button>
                        </div>

                        {olError && (
                          <span className={styles.fieldError}>
                            <AlertCircle size={14} aria-hidden="true" />
                            <span>{olError}</span>
                          </span>
                        )}

                        {(() => {
                          const visibleCandidates = olCandidates.filter((c) => !failedOlCoverIds[c.coverId]);
                          if (olSearched && !olBusy && !olError && visibleCandidates.length === 0) {
                            return (
                              <span className={styles.hint}>
                                Không tìm thấy ảnh bìa phù hợp trên Open Library. Hãy thử từ khóa khác hoặc tải ảnh trực tiếp.
                              </span>
                            );
                          }
                          if (visibleCandidates.length === 0) return null;
                          return (
                            <div className={bookStyles.olGrid} role="list" aria-label="Danh sách bìa gợi ý từ Open Library">
                              {visibleCandidates.map((cand) => {
                                const isSelected = coverUrlInput.trim() === cand.coverUrl;
                                return (
                                  <button
                                    key={cand.coverId}
                                    type="button"
                                    role="listitem"
                                    onClick={() => handleSelectOpenLibraryCover(cand)}
                                    className={`${bookStyles.olCard} ${isSelected ? bookStyles.olCardActive : ''}`}
                                    title={`${cand.title}${cand.authorName ? ` — ${cand.authorName}` : ''}`}
                                  >
                                    <div className={bookStyles.olThumbWrap}>
                                      {/* eslint-disable-next-line @next/next/no-img-element */}
                                      <img
                                        src={cand.previewUrl}
                                        alt={`Bìa gợi ý: ${cand.title}`}
                                        referrerPolicy="no-referrer"
                                        loading="lazy"
                                        className={bookStyles.olThumb}
                                        onError={() =>
                                          setFailedOlCoverIds((prev) => ({ ...prev, [cand.coverId]: true }))
                                        }
                                      />
                                    </div>
                                    <div className={bookStyles.olMeta}>
                                      <span className={bookStyles.olBookTitle}>{cand.title}</span>
                                      <span className={bookStyles.olBookSub}>
                                        {[cand.authorName, cand.firstPublishYear].filter(Boolean).join(' · ') || 'Open Library'}
                                      </span>
                                    </div>
                                  </button>
                                );
                              })}
                            </div>
                          );
                        })()}
                      </div>
                    </div>
                  )}

                  {coverTab === 'fallback' && (
                    <div className={styles.field}>
                      <p className={styles.pageSubtitle}>
                        {mode === 'create'
                          ? 'Sách sẽ dùng bìa chữ văn học 2:3 (font Lora, tên sách, tác giả và ngôn ngữ).'
                          : 'Gỡ ảnh bìa hiện tại để sách quay về bìa chữ mặc định 2:3.'}
                      </p>
                      {mode === 'edit' && book && book.coverSource !== 'none' && (
                        <div className={styles.formActions}>
                          <button
                            type="button"
                            disabled={coverBusy}
                            onClick={() => setConfirmRemoveCoverOpen(true)}
                            className={styles.btnDangerOutline}
                          >
                            <Trash2 size={15} aria-hidden="true" />
                            <span>Gỡ ảnh bìa hiện tại</span>
                          </button>
                        </div>
                      )}
                    </div>
                  )}
                </div>

                {/* Publish Status Card (Edit mode only — BR-23) */}
                {mode === 'edit' && book && (
                  <div className={styles.card}>
                    <h2 style={{ fontSize: 'var(--text-h3)', marginBottom: 'var(--space-2)' }}>
                      Trạng thái xuất bản
                    </h2>
                    <div className={bookStyles.metaRow} style={{ marginBottom: 'var(--space-3)' }}>
                      <span
                        className={`${bookStyles.pill} ${
                          book.publishStatus === 'published'
                            ? bookStyles.pillPublished
                            : book.publishStatus === 'hidden'
                              ? bookStyles.pillHidden
                              : bookStyles.pillDraft
                        }`}
                      >
                        {book.publishStatus === 'published' ? (
                          <CheckCircle2 size={12} aria-hidden="true" />
                        ) : book.publishStatus === 'hidden' ? (
                          <EyeOff size={12} aria-hidden="true" />
                        ) : (
                          <FileText size={12} aria-hidden="true" />
                        )}
                        <span>{PUBLISH_STATUS_LABELS[book.publishStatus]}</span>
                      </span>
                      <span className={styles.countBadge}>
                        {book.publishedChapterCount} / {book.totalChapterCount} chương công bố
                      </span>
                    </div>

                    {book.publishedChapterCount < 1 && (
                      <div className={bookStyles.warningBox} style={{ marginBottom: 'var(--space-3)' }}>
                        <AlertTriangle size={16} aria-hidden="true" style={{ flexShrink: 0 }} />
                        <span>
                          Sách chưa có chương công bố nào. Cần ít nhất 1 chương đã công bố để chuyển sang{' '}
                          <strong>Đã công bố</strong> (BR-23).
                        </span>
                      </div>
                    )}

                    {statusError && (
                      <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
                        <span>{statusError}</span>
                      </div>
                    )}
                    {statusSuccess && (
                      <div role="status" aria-live="polite" className={`${styles.alert} ${styles.alertSuccess}`}>
                        <span>{statusSuccess}</span>
                      </div>
                    )}

                    <div className={styles.rowActions}>
                      {book.publishStatus !== 'published' && (
                        <button
                          type="button"
                          disabled={statusBusy}
                          onClick={() => handleChangePublishStatus('published')}
                          className={styles.btnPrimary}
                        >
                          <Eye size={15} aria-hidden="true" />
                          <span>Công bố sách</span>
                        </button>
                      )}
                      {book.publishStatus === 'published' && (
                        <button
                          type="button"
                          disabled={statusBusy}
                          onClick={() => setConfirmHideOpen(true)}
                          className={styles.btnSecondary}
                        >
                          <EyeOff size={15} aria-hidden="true" />
                          <span>Ẩn sách</span>
                        </button>
                      )}
                      {book.publishStatus === 'hidden' && (
                        <button
                          type="button"
                          disabled={statusBusy}
                          onClick={() => handleChangePublishStatus('draft')}
                          className={styles.btnSecondary}
                        >
                          <FileText size={15} aria-hidden="true" />
                          <span>Chuyển về Nháp</span>
                        </button>
                      )}
                    </div>
                  </div>
                )}

                {/* Danger Zone Card (Edit mode only — BR-16) */}
                {mode === 'edit' && book && (
                  <div className={`${styles.card} ${bookStyles.dangerCard}`}>
                    <h2
                      style={{
                        fontSize: 'var(--text-h3)',
                        color: 'var(--color-danger)',
                        marginBottom: 'var(--space-2)',
                      }}
                    >
                      Vùng thao tác nguy hiểm
                    </h2>
                    <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-4)' }}>
                      Ưu tiên <strong>Ẩn sách</strong> nếu muốn giữ dữ liệu. Xóa cứng sẽ xóa vĩnh viễn sách cùng toàn bộ
                      chương, tủ sách, lịch sử đọc và ảnh bìa lưu trữ (BR-16).
                    </p>
                    <button
                      type="button"
                      onClick={() => setConfirmDeleteOpen(true)}
                      className={styles.btnDangerOutline}
                    >
                      <Trash2 size={15} aria-hidden="true" />
                      <span>Xóa vĩnh viễn cuốn sách này</span>
                    </button>
                  </div>
                )}
              </div>
            </div>
          )}

          <ConfirmDialog
            open={confirmHideOpen}
            title="Xác nhận ẩn sách"
            description={
              book ? (
                <>
                  Ẩn cuốn sách <strong>{book.title}</strong> sẽ lập tức chặn hiển thị sách và toàn bộ chương trên giao
                  diện công khai (BR-23). Dữ liệu vẫn được giữ nguyên để có thể công bố lại sau.
                </>
              ) : null
            }
            confirmLabel="Xác nhận ẩn sách"
            confirmingLabel="Đang ẩn…"
            confirming={statusBusy}
            confirmIcon={<EyeOff size={15} aria-hidden="true" />}
            onCancel={() => setConfirmHideOpen(false)}
            onConfirm={() => {
              void handleChangePublishStatus('hidden');
            }}
          />

          <ConfirmDialog
            open={confirmRemoveCoverOpen}
            title="Xác nhận gỡ ảnh bìa"
            description="Sách sẽ quay về sử dụng bìa chữ văn học mặc định 2:3. Nếu ảnh hiện tại là tệp đã tải lên, tệp ảnh sẽ được xóa khỏi kho lưu trữ."
            confirmLabel="Gỡ ảnh bìa"
            confirmingLabel="Đang gỡ…"
            confirming={coverBusy}
            confirmIcon={<Trash2 size={15} aria-hidden="true" />}
            onCancel={() => setConfirmRemoveCoverOpen(false)}
            onConfirm={handleConfirmRemoveCover}
          />

          <ConfirmDialog
            open={confirmDeleteOpen}
            title="Xác nhận xóa vĩnh viễn sách (BR-16)"
            description={
              book ? (
                <>
                  Bạn có chắc muốn xóa vĩnh viễn <strong>{book.title}</strong> cùng{' '}
                  <strong>{book.totalChapterCount} chương</strong>, toàn bộ đánh dấu tủ sách và lịch sử đọc của độc giả?
                  Hành động này không thể hoàn tác.
                </>
              ) : null
            }
            confirmLabel="Xóa vĩnh viễn"
            confirmingLabel="Đang xóa…"
            confirming={deletingBook}
            confirmIcon={<Trash2 size={15} aria-hidden="true" />}
            onCancel={() => setConfirmDeleteOpen(false)}
            onConfirm={handleConfirmDeleteBook}
          />
        </section>
      )}
    </AdminShell>
  );
}
