'use client';

import { AlertCircle, CheckCircle2, Pencil, Plus, RotateCcw, Trash2 } from 'lucide-react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { ApiClientError } from '@/lib/api-client';
import {
  deleteAdminCategory,
  listAdminCategories,
  type AdminCategoryDto,
} from '@/lib/category-client';
import { AdminShell } from './AdminShell';
import styles from './AdminShell.module.css';

function CategoriesContent() {
  const searchParams = useSearchParams();
  const flashStatus = searchParams.get('status');

  const [categories, setCategories] = useState<AdminCategoryDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [query, setQuery] = useState('');

  const [pendingDelete, setPendingDelete] = useState<AdminCategoryDto | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(() => {
    if (flashStatus === 'created') return 'Đã tạo thể loại mới thành công.';
    if (flashStatus === 'updated') return 'Đã cập nhật thông tin thể loại.';
    return null;
  });

  const loadCategories = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await listAdminCategories();
      setCategories(data);
    } catch (err) {
      if (err instanceof ApiClientError) {
        setLoadError(err.message);
      } else {
        setLoadError('Không thể tải danh sách thể loại. Vui lòng thử lại.');
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadCategories();
  }, [loadCategories]);

  useEffect(() => {
    if (!pendingDelete) return;
    function onKeyDown(e: KeyboardEvent) {
      if (e.key === 'Escape' && !deleting) {
        setPendingDelete(null);
      }
    }
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [pendingDelete, deleting]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return categories;
    return categories.filter(
      (cat) =>
        cat.name.toLowerCase().includes(q) ||
        cat.slug.toLowerCase().includes(q) ||
        (cat.description ?? '').toLowerCase().includes(q),
    );
  }, [categories, query]);

  async function confirmDelete() {
    if (!pendingDelete) return;
    setDeleting(true);
    setActionError(null);
    setActionSuccess(null);
    try {
      await deleteAdminCategory(pendingDelete.id);
      const deletedName = pendingDelete.name;
      setPendingDelete(null);
      setActionSuccess(`Đã xóa thể loại "${deletedName}".`);
      await loadCategories();
    } catch (err) {
      setPendingDelete(null);
      if (err instanceof ApiClientError) {
        setActionError(err.message);
      } else {
        setActionError('Không thể xóa thể loại lúc này. Vui lòng thử lại.');
      }
    } finally {
      setDeleting(false);
    }
  }

  return (
    <section>
      <div className={styles.pageHeader}>
        <div>
          <h1>Quản lý thể loại</h1>
          <p className={styles.pageSubtitle}>
            Quản lý danh mục thể loại văn học. Thể loại đang có sách liên kết sẽ được bảo vệ không thể xóa (BR-15).
          </p>
        </div>
        <Link href="/admin/categories/create" className={styles.btnPrimary}>
          <Plus size={16} aria-hidden="true" />
          <span>Thêm thể loại</span>
        </Link>
      </div>

      {actionSuccess && (
        <div role="status" className={`${styles.alert} ${styles.alertSuccess}`}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
            <CheckCircle2 size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
            <span>{actionSuccess}</span>
          </span>
        </div>
      )}

      {actionError && (
        <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
            <AlertCircle size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
            <span>{actionError}</span>
          </span>
        </div>
      )}

      <div className={styles.card}>
        <div className={styles.toolbar}>
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Tìm nhanh theo tên hoặc slug…"
            aria-label="Tìm nhanh thể loại"
            className={styles.searchInput}
          />
          <span className={styles.pageSubtitle}>
            Tổng: <strong>{filtered.length}</strong> / {categories.length} thể loại
          </span>
        </div>

        {loading ? (
          <p role="status" className={styles.pageSubtitle}>
            Đang tải danh sách thể loại…
          </p>
        ) : loadError ? (
          <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
            <span>{loadError}</span>
            <button type="button" onClick={() => void loadCategories()} className={styles.btnDangerOutline}>
              <RotateCcw size={14} aria-hidden="true" />
              <span>Thử lại</span>
            </button>
          </div>
        ) : filtered.length === 0 ? (
          <p className={styles.pageSubtitle}>
            {categories.length === 0
              ? 'Chưa có thể loại nào. Hãy nhấn "Thêm thể loại" để tạo mục đầu tiên.'
              : 'Không tìm thấy thể loại nào khớp với từ khóa lọc.'}
          </p>
        ) : (
          <div className={styles.tableWrap}>
            <table className={styles.table}>
              <thead>
                <tr>
                  <th>Tên thể loại</th>
                  <th>Slug</th>
                  <th>Mô tả</th>
                  <th>Số sách</th>
                  <th>Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((cat) => {
                  const inUse = cat.bookCount > 0;
                  return (
                    <tr key={cat.id}>
                      <td>
                        <strong>{cat.name}</strong>
                      </td>
                      <td>
                        <code className={styles.slugCode}>{cat.slug}</code>
                      </td>
                      <td style={{ color: 'var(--color-muted)', maxWidth: '380px' }}>
                        {cat.description || '—'}
                      </td>
                      <td>
                        <span className={`${styles.countBadge} ${inUse ? styles.countBadgeUsed : ''}`}>
                          {cat.bookCount} sách
                        </span>
                      </td>
                      <td>
                        <div className={styles.rowActions}>
                          <Link
                            href={`/admin/categories/${cat.id}/edit`}
                            className={styles.btnSecondary}
                            style={{ padding: '6px 12px', fontSize: 'var(--text-small)' }}
                          >
                            <Pencil size={14} aria-hidden="true" />
                            <span>Sửa</span>
                          </Link>
                          <button
                            type="button"
                            disabled={inUse}
                            onClick={() => {
                              setActionError(null);
                              setActionSuccess(null);
                              setPendingDelete(cat);
                            }}
                            title={
                              inUse
                                ? 'Không thể xóa thể loại đang có sách liên kết (BR-15).'
                                : `Xóa thể loại ${cat.name}`
                            }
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

      {pendingDelete && (
        <div
          className={styles.modalBackdrop}
          role="presentation"
          onClick={() => {
            if (!deleting) setPendingDelete(null);
          }}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="delete-cat-title"
            className={styles.modalDialog}
            onClick={(e) => e.stopPropagation()}
          >
            <h2 id="delete-cat-title" style={{ fontSize: 'var(--text-h3)', marginBottom: 'var(--space-2)' }}>
              Xác nhận xóa thể loại
            </h2>
            <p style={{ margin: 0, color: 'var(--color-muted)', fontSize: 'var(--text-small)' }}>
              Bạn có chắc chắn muốn xóa thể loại <strong>{pendingDelete.name}</strong> (
              <code>{pendingDelete.slug}</code>)? Hành động này không thể hoàn tác.
            </p>
            <div className={styles.modalActions}>
              <button
                type="button"
                disabled={deleting}
                onClick={() => setPendingDelete(null)}
                className={styles.btnSecondary}
              >
                Hủy
              </button>
              <button
                type="button"
                disabled={deleting}
                onClick={() => void confirmDelete()}
                className={styles.btnDanger}
              >
                <Trash2 size={15} aria-hidden="true" />
                <span>{deleting ? 'Đang xóa…' : 'Xác nhận xóa'}</span>
              </button>
            </div>
          </div>
        </div>
      )}
    </section>
  );
}

export function AdminCategoriesList() {
  return <AdminShell>{() => <CategoriesContent />}</AdminShell>;
}
