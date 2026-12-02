'use client';

import { AlertCircle, ArrowLeft, RotateCcw, Save } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useState } from 'react';
import { ApiClientError } from '@/lib/api-client';
import {
  createAdminCategory,
  getAdminCategory,
  updateAdminCategory,
} from '@/lib/category-client';
import {
  buildCategoryPatchPayload,
  categoryFormSchema,
  normalizeNfcTrim,
  slugifyCategoryName,
  type CategoryFormValues,
} from '@/lib/category-schemas';
import { AdminShell } from './AdminShell';
import styles from './AdminShell.module.css';

interface AdminCategoryFormProps {
  mode: 'create' | 'edit';
  categoryId?: string;
}

type LoadErrorState = {
  kind: 'not-found' | 'transient';
  message: string;
} | null;

function CategoryFormInner({ mode, categoryId }: AdminCategoryFormProps) {
  const router = useRouter();
  const isEdit = mode === 'edit';

  const [name, setName] = useState('');
  const [slug, setSlug] = useState('');
  const [originalSlug, setOriginalSlug] = useState('');
  const [description, setDescription] = useState('');
  const [initialValues, setInitialValues] = useState<CategoryFormValues | null>(null);

  const [loading, setLoading] = useState(isEdit);
  const [loadError, setLoadError] = useState<LoadErrorState>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const loadCategory = useCallback(async () => {
    if (!isEdit || !categoryId) return;
    setLoading(true);
    setLoadError(null);
    try {
      const cat = await getAdminCategory(categoryId);
      const loaded: CategoryFormValues = {
        name: cat.name,
        slug: cat.slug,
        description: cat.description ?? '',
      };
      setName(loaded.name);
      setSlug(loaded.slug);
      setOriginalSlug(loaded.slug);
      setDescription(loaded.description);
      setInitialValues(loaded);
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 404) {
        setLoadError({ kind: 'not-found', message: 'Không tìm thấy thể loại yêu cầu.' });
      } else if (err instanceof ApiClientError) {
        setLoadError({ kind: 'transient', message: err.message });
      } else {
        setLoadError({
          kind: 'transient',
          message: 'Không thể tải thông tin thể loại do lỗi kết nối. Vui lòng thử lại.',
        });
      }
    } finally {
      setLoading(false);
    }
  }, [categoryId, isEdit]);

  useEffect(() => {
    void loadCategory();
  }, [loadCategory]);

  async function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setFormError(null);
    setFieldErrors({});

    const parsed = categoryFormSchema.safeParse({
      name,
      slug,
      description,
    });
    if (!parsed.success) {
      const nextErrors: Record<string, string> = {};
      for (const issue of parsed.error.issues) {
        const key = String(issue.path[0] ?? 'form');
        if (!nextErrors[key]) {
          nextErrors[key] = issue.message;
        }
      }
      setFieldErrors(nextErrors);
      return;
    }

    setSubmitting(true);
    try {
      if (isEdit && categoryId) {
        const patch = initialValues
          ? buildCategoryPatchPayload(initialValues, parsed.data)
          : parsed.data;
        if (Object.keys(patch).length > 0) {
          await updateAdminCategory(categoryId, patch);
          router.push('/admin/categories?status=updated');
        } else {
          router.push('/admin/categories');
        }
      } else {
        await createAdminCategory(parsed.data);
        router.push('/admin/categories?status=created');
      }
      router.refresh();
    } catch (err) {
      if (err instanceof ApiClientError) {
        if (err.fields) {
          const mapped: Record<string, string> = {};
          for (const [key, messages] of Object.entries(err.fields)) {
            if (messages.length > 0) mapped[key] = messages[0];
          }
          setFieldErrors(mapped);
        }
        setFormError(err.message);
      } else {
        setFormError('Không thể kết nối tới máy chủ. Vui lòng thử lại.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  const autoSlugPreview = !isEdit && !slug.trim() ? slugifyCategoryName(name) : '';
  const nfcDescriptionLength = normalizeNfcTrim(description).length;

  return (
    <section>
      <nav aria-label="Breadcrumb" className={styles.breadcrumb}>
        <Link href="/admin">Quản trị</Link>
        <span aria-hidden="true">/</span>
        <Link href="/admin/categories">Thể loại</Link>
        <span aria-hidden="true">/</span>
        <span>{isEdit ? 'Chỉnh sửa' : 'Thêm mới'}</span>
      </nav>

      <div className={styles.pageHeader}>
        <div>
          <h1>{isEdit ? 'Chỉnh sửa thể loại' : 'Thêm thể loại mới'}</h1>
          <p className={styles.pageSubtitle}>
            {isEdit
              ? 'Cập nhật tên, mô tả hoặc slug (nên giữ ổn định slug cũ để không vỡ liên kết).'
              : 'Tạo thể loại văn học mới. Slug sẽ tự sinh từ tên nếu bạn để trống.'}
          </p>
        </div>
        <Link href="/admin/categories" className={styles.btnSecondary}>
          <ArrowLeft size={16} aria-hidden="true" />
          <span>Quay lại danh sách</span>
        </Link>
      </div>

      <div className={styles.card}>
        {loading ? (
          <p role="status" className={styles.pageSubtitle}>
            Đang tải dữ liệu thể loại…
          </p>
        ) : loadError ? (
          <div role="alert" className={`${styles.alert} ${styles.alertError}`} style={{ marginBottom: 0 }}>
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
              <AlertCircle size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
              <span>{loadError.message}</span>
            </span>
            <div style={{ display: 'flex', gap: 'var(--space-2)', flexWrap: 'wrap' }}>
              {loadError.kind === 'transient' && (
                <button
                  type="button"
                  onClick={() => void loadCategory()}
                  className={styles.btnDangerOutline}
                >
                  <RotateCcw size={14} aria-hidden="true" />
                  <span>Thử lại</span>
                </button>
              )}
              <Link href="/admin/categories" className={styles.btnSecondary}>
                Về danh sách thể loại
              </Link>
            </div>
          </div>
        ) : (
          <>
            {formError && (
              <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                  <AlertCircle size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
                  <span>{formError}</span>
                </span>
              </div>
            )}

            <form onSubmit={handleSubmit} className={styles.form} noValidate>
              <div className={styles.field}>
                <label htmlFor="cat-name" className={styles.label}>
                  Tên thể loại <span aria-hidden="true">*</span>
                </label>
                <input
                  id="cat-name"
                  name="name"
                  type="text"
                  maxLength={300}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className={`${styles.input} ${fieldErrors.name ? styles.inputError : ''}`}
                  aria-invalid={Boolean(fieldErrors.name)}
                  aria-describedby={fieldErrors.name ? 'err-cat-name' : undefined}
                  placeholder="Ví dụ: Thơ ca hiện đại"
                  disabled={submitting}
                />
                {fieldErrors.name && (
                  <span id="err-cat-name" className={styles.fieldError} role="alert">
                    <AlertCircle size={14} aria-hidden="true" />
                    <span>{fieldErrors.name}</span>
                  </span>
                )}
              </div>

              <div className={styles.field}>
                <label htmlFor="cat-slug" className={styles.label}>
                  Slug URL {isEdit ? '' : '(tùy chọn)'}
                </label>
                <input
                  id="cat-slug"
                  name="slug"
                  type="text"
                  maxLength={120}
                  value={slug}
                  onChange={(e) => setSlug(e.target.value)}
                  className={`${styles.input} ${fieldErrors.slug ? styles.inputError : ''}`}
                  aria-invalid={Boolean(fieldErrors.slug)}
                  aria-describedby={fieldErrors.slug ? 'err-cat-slug' : 'hint-cat-slug'}
                  placeholder={isEdit ? originalSlug : 'Để trống để tự tạo từ tên thể loại'}
                  disabled={submitting}
                />
                {fieldErrors.slug ? (
                  <span id="err-cat-slug" className={styles.fieldError} role="alert">
                    <AlertCircle size={14} aria-hidden="true" />
                    <span>{fieldErrors.slug}</span>
                  </span>
                ) : (
                  <span id="hint-cat-slug" className={styles.hint}>
                    {isEdit ? (
                      <>
                        Slug hiện tại: <code className={styles.slugCode}>{originalSlug}</code>. Để trống hoặc giữ nguyên để bảo toàn URL cũ.
                      </>
                    ) : autoSlugPreview ? (
                      <>
                        Slug tự động dự kiến: <code className={styles.slugCode}>{autoSlugPreview}</code>
                      </>
                    ) : (
                      'Chỉ gồm chữ thường không dấu, số và dấu gạch ngang (-).'
                    )}
                  </span>
                )}
              </div>

              <div className={styles.field}>
                <label htmlFor="cat-desc" className={styles.label}>
                  Mô tả ngắn (tùy chọn)
                </label>
                <textarea
                  id="cat-desc"
                  name="description"
                  maxLength={3000}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  className={`${styles.textarea} ${fieldErrors.description ? styles.inputError : ''}`}
                  aria-invalid={Boolean(fieldErrors.description)}
                  aria-describedby={fieldErrors.description ? 'err-cat-desc' : 'hint-cat-desc'}
                  placeholder="Giới thiệu ngắn gọn về thể loại văn học này…"
                  disabled={submitting}
                />
                {fieldErrors.description ? (
                  <span id="err-cat-desc" className={styles.fieldError} role="alert">
                    <AlertCircle size={14} aria-hidden="true" />
                    <span>{fieldErrors.description}</span>
                  </span>
                ) : (
                  <span id="hint-cat-desc" className={styles.hint}>
                    {nfcDescriptionLength} / 1000 ký tự
                  </span>
                )}
              </div>

              <div className={styles.formActions}>
                <button type="submit" disabled={submitting} className={styles.btnPrimary}>
                  <Save size={16} aria-hidden="true" />
                  <span>{submitting ? 'Đang lưu…' : isEdit ? 'Lưu thay đổi' : 'Tạo thể loại'}</span>
                </button>
                <Link href="/admin/categories" className={styles.btnSecondary}>
                  Hủy
                </Link>
              </div>
            </form>
          </>
        )}
      </div>
    </section>
  );
}

export function AdminCategoryForm(props: AdminCategoryFormProps) {
  return <AdminShell>{() => <CategoryFormInner {...props} />}</AdminShell>;
}
