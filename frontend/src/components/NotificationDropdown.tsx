'use client';

import { Bell, BookOpen, CheckCheck, Sparkles } from 'lucide-react';
import Link from 'next/link';
import { useEffect, useId, useState } from 'react';
import { apiFetch } from '@/lib/api-client';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import styles from './PublicShell.module.css';
import { useHeaderDisclosure } from './useHeaderDisclosure';

const SEEN_STORAGE_KEY = 'library_notifications_seen_at';

function readSeenTimestamp(): number {
  try {
    const raw = localStorage.getItem(SEEN_STORAGE_KEY);
    if (!raw) return 0;
    const parsed = Number(raw);
    return Number.isFinite(parsed) ? parsed : 0;
  } catch {
    return 0;
  }
}

function saveSeenTimestamp(ts: number): void {
  try {
    localStorage.setItem(SEEN_STORAGE_KEY, String(ts));
  } catch {
    // EX-25: Graceful fallback when localStorage is unavailable
  }
}

function formatDateVi(iso: string | null): string {
  if (!iso) return 'Mới cập nhật';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return 'Mới cập nhật';
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).format(date);
}

export function NotificationDropdown() {
  const panelId = useId();
  const { open, setOpen, rootRef, triggerRef } = useHeaderDisclosure();
  const [status, setStatus] = useState<'idle' | 'loading' | 'ready' | 'error'>('idle');
  const [items, setItems] = useState<PublicBookSummaryDto[]>([]);
  const [hasUnread, setHasUnread] = useState(false);

  useEffect(() => {
    const seenAt = readSeenTimestamp();
    // Show subtle indicator if user hasn't checked notifications in the last 24h
    if (seenAt === 0 || Date.now() - seenAt > 24 * 60 * 60 * 1000) {
      setHasUnread(true);
    }
  }, []);

  async function loadNotifications() {
    setStatus('loading');
    try {
      const res = await apiFetch<PublicBookSummaryDto[]>(
        '/api/v1/books?sort=latest&page=1&pageSize=5',
        { method: 'GET' },
      );
      setItems(res.data);
      setStatus('ready');
    } catch {
      setStatus('error');
    }
  }

  function handleToggle() {
    const nextOpen = !open;
    setOpen(nextOpen);
    if (nextOpen) {
      setHasUnread(false);
      saveSeenTimestamp(Date.now());
      if (status === 'idle' || status === 'error') {
        void loadNotifications();
      }
    }
  }

  function handleMarkAllRead() {
    setHasUnread(false);
    saveSeenTimestamp(Date.now());
  }

  return (
    <div ref={rootRef} className={styles.notificationWrap}>
      <button
        ref={triggerRef}
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        aria-label="Thông báo"
        title="Thông báo"
        onClick={handleToggle}
        className={styles.notificationBtn}
      >
        <Bell size={15} aria-hidden="true" />
        {hasUnread && <span className={styles.notificationDot} aria-hidden="true" />}
      </button>

      <div
        id={panelId}
        hidden={!open}
        className={`${styles.headerPopover} ${styles.notificationPopover}`}
      >
        <div className={styles.notificationHeader}>
          <span className={styles.notificationTitle}>
            <Sparkles size={14} aria-hidden="true" />
            <span>Thông báo</span>
          </span>
          <button
            type="button"
            className={styles.notificationAction}
            onClick={handleMarkAllRead}
          >
            <CheckCheck size={14} aria-hidden="true" />
            <span>Đã đọc</span>
          </button>
        </div>

        {status === 'loading' && (
          <p role="status" className={styles.categoryMessage}>
            Đang tải cập nhật mới…
          </p>
        )}

        {status === 'error' && (
          <div className={styles.categoryMessage}>
            <span role="status">Không thể tải thông báo lúc này.</span>
            <button
              type="button"
              className={styles.categoryRetry}
              onClick={() => void loadNotifications()}
            >
              Thử lại
            </button>
          </div>
        )}

        {status === 'ready' && items.length === 0 && (
          <p className={styles.categoryMessage}>Chưa có thông báo mới nào từ thư viện.</p>
        )}

        {status === 'ready' && items.length > 0 && (
          <ul className={styles.notificationList}>
            {items.map((book) => (
              <li key={book.id}>
                <Link
                  href={`/books/${encodeURIComponent(book.slug)}`}
                  className={styles.notificationItem}
                  onClick={() => setOpen(false)}
                >
                  <span className={styles.notificationIcon} aria-hidden="true">
                    <BookOpen size={15} />
                  </span>
                  <span className={styles.notificationBody}>
                    <span className={styles.notificationItemTitle}>{book.title}</span>
                    <span className={styles.notificationItemMeta}>
                      {book.authorName} · {book.publishedChapterCount} chương · {formatDateVi(book.latestChapterAt)}
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}

        <div className={styles.notificationFooter}>
          <Link
            href="/books?sort=latest"
            className={styles.notificationFooterLink}
            onClick={() => setOpen(false)}
          >
            Xem tất cả sách mới cập nhật →
          </Link>
        </div>
      </div>
    </div>
  );
}
