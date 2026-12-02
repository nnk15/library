'use client';

import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Lock,
  RotateCcw,
  Unlock,
  Users,
} from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import {
  listAdminReaders,
  updateAdminReaderStatus,
  type AdminReaderDto,
} from '@/lib/admin-client';
import { ApiClientError, type PaginationMeta } from '@/lib/api-client';
import { AdminShell } from './AdminShell';
import { ConfirmDialog } from './ConfirmDialog';
import bookStyles from './AdminBook.module.css';
import styles from './AdminShell.module.css';

export function AdminUsersList() {
  const [readers, setReaders] = useState<AdminReaderDto[]>([]);
  const [pagination, setPagination] = useState<PaginationMeta | null>(null);
  const [qInput, setQInput] = useState('');
  const [qApplied, setQApplied] = useState('');
  const [statusFilter, setStatusFilter] = useState<'active' | 'locked' | ''>('');
  const [page, setPage] = useState(1);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [confirmTarget, setConfirmTarget] = useState<{
    reader: AdminReaderDto;
    nextStatus: 'active' | 'locked';
  } | null>(null);
  const [busy, setBusy] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await listAdminReaders({
        q: qApplied,
        status: statusFilter,
        page,
        pageSize: 12,
      });
      setReaders(res.data);
      setPagination(res.pagination ?? null);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể tải danh sách độc giả.');
    } finally {
      setLoading(false);
    }
  }, [qApplied, statusFilter, page]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  function handleSearch(e: React.FormEvent) {
    e.preventDefault();
    setPage(1);
    setQApplied(qInput.trim());
  }

  async function handleConfirmStatus() {
    if (!confirmTarget) return;
    setBusy(true);
    setActionError(null);
    setNotice(null);
    try {
      await updateAdminReaderStatus(confirmTarget.reader.id, confirmTarget.nextStatus);
      const actionText =
        confirmTarget.nextStatus === 'locked'
          ? `Đã khóa tài khoản ${confirmTarget.reader.email} và thu hồi ngay toàn bộ phiên đăng nhập (BR-14).`
          : `Đã mở khóa tài khoản ${confirmTarget.reader.email}. Độc giả có thể đăng nhập lại với phiên mới.`;
      const droppedFromFilter =
        statusFilter !== '' && confirmTarget.nextStatus !== statusFilter;
      setConfirmTarget(null);
      setNotice(actionText);
      if (droppedFromFilter && readers.length <= 1 && page > 1) {
        setPage((p) => Math.max(1, p - 1));
      } else {
        await loadData();
      }
    } catch (err) {
      setConfirmTarget(null);
      setActionError(err instanceof ApiClientError ? err.message : 'Không thể cập nhật trạng thái độc giả.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <AdminShell>
      {() => (
        <section>
          <div className={styles.pageHeader}>
            <div>
              <h1>Quản lý độc giả</h1>
              <p className={styles.pageSubtitle}>
                Quản lý tài khoản Độc giả (chỉ hiển thị vai trò Reader). Khóa tài khoản sẽ thu hồi mọi phiên ngay lập tức (BR-14).
              </p>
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
            <form onSubmit={handleSearch} className={bookStyles.filterBar} aria-label="Bộ lọc độc giả">
              <div className={bookStyles.filterField}>
                <label htmlFor="reader-search" className={bookStyles.filterLabel}>
                  Tìm email / tên hiển thị
                </label>
                <div style={{ display: 'flex', gap: '8px' }}>
                  <input
                    id="reader-search"
                    type="search"
                    value={qInput}
                    onChange={(e) => setQInput(e.target.value)}
                    placeholder="VD: reader@example.com…"
                    className={styles.input}
                  />
                  <button type="submit" className={styles.btnSecondary}>
                    Tìm
                  </button>
                </div>
              </div>

              <div className={bookStyles.filterField}>
                <label htmlFor="reader-status" className={bookStyles.filterLabel}>
                  Trạng thái
                </label>
                <select
                  id="reader-status"
                  value={statusFilter}
                  onChange={(e) => {
                    setStatusFilter(e.target.value as 'active' | 'locked' | '');
                    setPage(1);
                  }}
                  className={bookStyles.select}
                >
                  <option value="">Tất cả</option>
                  <option value="active">Đang hoạt động</option>
                  <option value="locked">Đã khóa</option>
                </select>
              </div>
            </form>

            {loading ? (
              <p role="status" className={styles.pageSubtitle}>
                Đang tải danh sách độc giả…
              </p>
            ) : error ? (
              <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
                <span>{error}</span>
                <button type="button" onClick={loadData} className={styles.btnDangerOutline}>
                  <RotateCcw size={14} aria-hidden="true" />
                  <span>Thử lại</span>
                </button>
              </div>
            ) : readers.length === 0 ? (
              <div style={{ textAlign: 'center', paddingBlock: 'var(--space-6)' }}>
                <Users size={32} style={{ color: 'var(--color-muted)', marginBottom: '8px' }} aria-hidden="true" />
                <p style={{ color: 'var(--color-muted)', margin: 0 }}>
                  Chưa có tài khoản độc giả nào phù hợp bộ lọc.
                </p>
              </div>
            ) : (
              <>
                <div className={styles.tableWrap}>
                  <table className={styles.table}>
                    <thead>
                      <tr>
                        <th>Độc giả</th>
                        <th>Email</th>
                        <th>Trạng thái</th>
                        <th>Thao tác</th>
                      </tr>
                    </thead>
                    <tbody>
                      {readers.map((reader) => (
                        <tr key={reader.id}>
                          <td style={{ fontWeight: 600 }}>{reader.displayName}</td>
                          <td>{reader.email}</td>
                          <td>
                            {reader.status === 'active' ? (
                              <span className={`${bookStyles.pill} ${bookStyles.pillPublished}`}>Hoạt động</span>
                            ) : (
                              <span className={`${bookStyles.pill} ${bookStyles.pillHidden}`}>Đã khóa</span>
                            )}
                          </td>
                          <td>
                            {reader.status === 'active' ? (
                              <button
                                type="button"
                                onClick={() => setConfirmTarget({ reader, nextStatus: 'locked' })}
                                className={styles.btnDangerOutline}
                              >
                                <Lock size={14} aria-hidden="true" />
                                <span>Khóa tài khoản</span>
                              </button>
                            ) : (
                              <button
                                type="button"
                                onClick={() => setConfirmTarget({ reader, nextStatus: 'active' })}
                                className={styles.btnSecondary}
                              >
                                <Unlock size={14} aria-hidden="true" />
                                <span>Mở khóa</span>
                              </button>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {pagination && pagination.totalPages > 1 && (
                  <nav aria-label="Phân trang độc giả" className={bookStyles.paginationBar}>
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

          <ConfirmDialog
            open={confirmTarget !== null}
            title={
              confirmTarget?.nextStatus === 'locked'
                ? 'Xác nhận khóa tài khoản độc giả'
                : 'Xác nhận mở khóa tài khoản độc giả'
            }
            description={
              confirmTarget ? (
                confirmTarget.nextStatus === 'locked' ? (
                  <>
                    Khóa tài khoản <strong>{confirmTarget.reader.email}</strong> sẽ chặn đăng nhập mới và{' '}
                    <strong>thu hồi ngay lập tức mọi phiên đang hoạt động</strong> (BR-14). Độc giả vẫn đọc được nội dung
                    công khai như khách.
                  </>
                ) : (
                  <>
                    Mở khóa tài khoản <strong>{confirmTarget.reader.email}</strong>? Các phiên cũ trước khi khóa vẫn hết
                    hiệu lực — độc giả cần đăng nhập lại bình thường.
                  </>
                )
              ) : null
            }
            confirmLabel={confirmTarget?.nextStatus === 'locked' ? 'Xác nhận khóa' : 'Xác nhận mở khóa'}
            confirmingLabel="Đang xử lý…"
            confirming={busy}
            confirmIcon={
              confirmTarget?.nextStatus === 'locked' ? (
                <Lock size={15} aria-hidden="true" />
              ) : (
                <Unlock size={15} aria-hidden="true" />
              )
            }
            onCancel={() => setConfirmTarget(null)}
            onConfirm={handleConfirmStatus}
          />
        </section>
      )}
    </AdminShell>
  );
}
