'use client';

import { ArrowRight, BookOpen, FolderTree } from 'lucide-react';
import Link from 'next/link';
import { AdminShell } from './AdminShell';
import styles from './AdminShell.module.css';

export function AdminHomeClient() {
  return (
    <AdminShell>
      {(user) => (
        <section
          className={styles.card}
          style={{ borderLeft: '4px solid var(--color-primary)' }}
        >
          <h1>Xin chào, {user.displayName}</h1>
          <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-5)' }}>
            Phiên quản trị đã được xác thực ({user.email}). Chọn phân hệ bên dưới để quản lý thư viện.
          </p>

          <div style={{ display: 'flex', gap: 'var(--space-3)', flexWrap: 'wrap' }}>
            <Link href="/admin/books" className={styles.btnPrimary}>
              <BookOpen size={16} aria-hidden="true" />
              <span>Quản lý sách</span>
              <ArrowRight size={16} aria-hidden="true" />
            </Link>
            <Link href="/admin/categories" className={styles.btnSecondary}>
              <FolderTree size={16} aria-hidden="true" />
              <span>Quản lý thể loại</span>
              <ArrowRight size={16} aria-hidden="true" />
            </Link>
            <Link href="/" className={styles.btnSecondary}>
              Xem thư viện công khai
            </Link>
          </div>
        </section>
      )}
    </AdminShell>
  );
}
