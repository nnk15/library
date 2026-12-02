'use client';

import { Info, X } from 'lucide-react';
import { usePathname } from 'next/navigation';
import { useEffect, useState } from 'react';
import { consumeResumeNotice } from '@/lib/resume-notice';
import styles from './AdminShell.module.css';

/**
 * Displays cross-page BR-22 unavailability notices handed off via sessionStorage
 * when Reader clicks "Đọc tiếp" and is redirected to /books/{bookSlug} or /books.
 */
export function ResumeNoticeBanner() {
  const pathname = usePathname();
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    if (!pathname) return;
    const pending = consumeResumeNotice(pathname);
    if (pending) {
      setNotice(pending);
    }
  }, [pathname]);

  if (!notice) return null;

  return (
    <div
      role="status"
      aria-live="polite"
      className={`${styles.alert} ${styles.alertWarning}`}
      style={{ marginBottom: 'var(--space-5)' }}
    >
      <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
        <Info size={18} aria-hidden="true" />
        <span>{notice}</span>
      </span>
      <button
        type="button"
        onClick={() => setNotice(null)}
        aria-label="Đóng thông báo"
        style={{
          background: 'transparent',
          border: 'none',
          color: 'inherit',
          cursor: 'pointer',
          padding: '4px',
          display: 'inline-flex',
          alignItems: 'center',
        }}
      >
        <X size={16} aria-hidden="true" />
      </button>
    </div>
  );
}
