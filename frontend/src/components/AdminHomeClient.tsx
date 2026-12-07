'use client';

import {
  AlertCircle,
  ArrowRight,
  BookOpen,
  FileText,
  FolderTree,
  RotateCcw,
  Users,
} from 'lucide-react';
import Link from 'next/link';
import { useCallback, useEffect, useState } from 'react';
import { getAdminDashboard, type AdminDashboardDto } from '@/lib/admin-client';
import { ApiClientError } from '@/lib/api-client';
import { AdminAnalytics } from './AdminAnalytics';
import { AdminShell } from './AdminShell';
import styles from './AdminShell.module.css';

export function AdminHomeClient() {
  const [stats, setStats] = useState<AdminDashboardDto | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadStats = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await getAdminDashboard();
      setStats(data);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể tải số liệu tổng quan.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadStats();
  }, [loadStats]);

  const statCardStyle: React.CSSProperties = {
    background: 'var(--color-surface)',
    border: '1px solid var(--color-border-subtle)',
    borderRadius: 'var(--radius-lg)',
    padding: 'var(--space-5)',
    boxShadow: 'var(--shadow-sm)',
    display: 'flex',
    flexDirection: 'column',
    gap: '8px',
  };

  return (
    <AdminShell>
      {(user) => (
        <section>
          <div className={styles.pageHeader}>
            <div>
              <h1>Dashboard Quản trị</h1>
              <p className={styles.pageSubtitle}>
                Xin chào <strong>{user.displayName}</strong> ({user.email}). Toàn bộ số liệu dưới đây được tổng hợp trực tiếp từ PostgreSQL.
              </p>
            </div>
            <Link href="/" className={styles.btnSecondary}>
              Xem thư viện công khai
            </Link>
          </div>

          {error && (
            <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                <AlertCircle size={16} aria-hidden="true" />
                <span>{error}</span>
              </span>
              <button type="button" onClick={loadStats} className={styles.btnDangerOutline}>
                <RotateCcw size={14} aria-hidden="true" />
                <span>Thử lại</span>
              </button>
            </div>
          )}

          {loading ? (
            <p role="status" className={styles.pageSubtitle}>
              Đang tải thống kê thư viện…
            </p>
          ) : stats ? (
            <>
              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
                  gap: 'var(--space-4)',
                  marginBottom: 'var(--space-6)',
                }}
              >
                <div style={statCardStyle}>
                  <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', color: 'var(--color-muted)', fontSize: 'var(--text-small)', fontWeight: 600 }}>
                    <BookOpen size={16} aria-hidden="true" />
                    <span>Tổng số sách</span>
                  </span>
                  <strong style={{ fontSize: '2rem', lineHeight: 1.1 }}>{stats.totalBooks}</strong>
                  <span className={styles.pageSubtitle}>
                    {stats.publishedBooks} công bố · {stats.draftBooks} nháp · {stats.hiddenBooks} ẩn
                  </span>
                </div>

                <div style={statCardStyle}>
                  <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', color: 'var(--color-muted)', fontSize: 'var(--text-small)', fontWeight: 600 }}>
                    <FileText size={16} aria-hidden="true" />
                    <span>Tổng số chương</span>
                  </span>
                  <strong style={{ fontSize: '2rem', lineHeight: 1.1 }}>{stats.totalChapters}</strong>
                  <span className={styles.pageSubtitle}>{stats.publishedChapters} chương đang công bố</span>
                </div>

                <div style={statCardStyle}>
                  <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', color: 'var(--color-muted)', fontSize: 'var(--text-small)', fontWeight: 600 }}>
                    <FolderTree size={16} aria-hidden="true" />
                    <span>Thể loại</span>
                  </span>
                  <strong style={{ fontSize: '2rem', lineHeight: 1.1 }}>{stats.totalCategories}</strong>
                  <span className={styles.pageSubtitle}>Phân loại văn học một cấp</span>
                </div>

                <div style={statCardStyle}>
                  <span style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', color: 'var(--color-muted)', fontSize: 'var(--text-small)', fontWeight: 600 }}>
                    <Users size={16} aria-hidden="true" />
                    <span>Độc giả đăng ký</span>
                  </span>
                  <strong style={{ fontSize: '2rem', lineHeight: 1.1 }}>{stats.totalReaders}</strong>
                  <span className={styles.pageSubtitle}>
                    {stats.activeReaders} hoạt động · {stats.lockedReaders} đang khóa
                  </span>
                </div>
              </div>

              <AdminAnalytics />

              <div className={styles.card}>
                <h2 style={{ fontSize: 'var(--text-h3)', marginBottom: 'var(--space-4)' }}>Thao tác nhanh</h2>
                <div style={{ display: 'flex', gap: 'var(--space-3)', flexWrap: 'wrap' }}>
                  <Link href="/admin/books" className={styles.btnPrimary}>
                    <BookOpen size={16} aria-hidden="true" />
                    <span>Quản lý sách &amp; chương</span>
                    <ArrowRight size={16} aria-hidden="true" />
                  </Link>
                  <Link href="/admin/categories" className={styles.btnSecondary}>
                    <FolderTree size={16} aria-hidden="true" />
                    <span>Quản lý thể loại</span>
                  </Link>
                  <Link href="/admin/users" className={styles.btnSecondary}>
                    <Users size={16} aria-hidden="true" />
                    <span>Quản lý độc giả</span>
                  </Link>
                </div>
              </div>
            </>
          ) : null}
        </section>
      )}
    </AdminShell>
  );
}
