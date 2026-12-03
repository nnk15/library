'use client';

import { ArrowRight, BookMarked, BookOpen, Compass, History, LogIn } from 'lucide-react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useEffect, useState } from 'react';
import { listBookmarks, listHistory, type HistoryItemDto } from '@/lib/account-client';
import { getSessionState } from '@/lib/auth-client';
import styles from './PublicShell.module.css';

interface SidebarPersonalState {
  loaded: boolean;
  isReader: boolean;
  bookmarkTotal: number;
  historyTotal: number;
  recentHistory: HistoryItemDto[];
}

export function PublicSidebar() {
  const pathname = usePathname() || '/';
  const [personal, setPersonal] = useState<SidebarPersonalState>({
    loaded: false,
    isReader: false,
    bookmarkTotal: 0,
    historyTotal: 0,
    recentHistory: [],
  });

  useEffect(() => {
    let active = true;
    getSessionState()
      .then(async (session) => {
        if (!active) return;
        if (session.status !== 'authenticated' || session.user?.role !== 'reader') {
          setPersonal({
            loaded: true,
            isReader: false,
            bookmarkTotal: 0,
            historyTotal: 0,
            recentHistory: [],
          });
          return;
        }
        const [historyRes, bookmarksRes] = await Promise.allSettled([
          listHistory(1, 3),
          listBookmarks(1, 1),
        ]);
        if (!active) return;
        const recentHistory =
          historyRes.status === 'fulfilled' ? historyRes.value.data : [];
        const historyTotal =
          historyRes.status === 'fulfilled'
            ? historyRes.value.pagination?.totalItems ?? recentHistory.length
            : 0;
        const bookmarkTotal =
          bookmarksRes.status === 'fulfilled'
            ? bookmarksRes.value.pagination?.totalItems ?? bookmarksRes.value.data.length
            : 0;

        setPersonal({
          loaded: true,
          isReader: true,
          bookmarkTotal,
          historyTotal,
          recentHistory,
        });
      })
      .catch(() => {
        if (!active) return;
        setPersonal((prev) => ({ ...prev, loaded: true }));
      });

    return () => {
      active = false;
    };
  }, [pathname]);

  const isHistory = pathname === '/account/history';
  const isLibrary = pathname === '/account/bookshelf';

  return (
    <aside className={styles.sidebar} aria-label="Menu cá nhân">
      <div className={styles.sidebarSticky}>
        <div className={styles.sidebarSection}>
          <div className={styles.sidebarEyebrow}>Không gian của bạn</div>
          <nav aria-label="Lịch sử và Thư viện của bạn" className={styles.sidebarNav}>
            <Link
              href="/account/history"
              aria-current={isHistory ? 'page' : undefined}
              className={`${styles.sidebarLink} ${isHistory ? styles.sidebarLinkActive : ''}`}
            >
              <span className={styles.sidebarLinkMain}>
                <History size={18} aria-hidden="true" className={styles.sidebarIcon} />
                <span>Lịch sử</span>
              </span>
              {personal.isReader && personal.historyTotal > 0 && (
                <span className={styles.sidebarBadge}>{personal.historyTotal}</span>
              )}
            </Link>

            <Link
              href="/account/bookshelf"
              aria-current={isLibrary ? 'page' : undefined}
              className={`${styles.sidebarLink} ${isLibrary ? styles.sidebarLinkActive : ''}`}
            >
              <span className={styles.sidebarLinkMain}>
                <BookMarked size={18} aria-hidden="true" className={styles.sidebarIcon} />
                <span>Thư viện của bạn</span>
              </span>
              {personal.isReader && personal.bookmarkTotal > 0 && (
                <span className={styles.sidebarBadge}>{personal.bookmarkTotal}</span>
              )}
            </Link>
          </nav>
        </div>

        <hr className={styles.sidebarDivider} />

        {personal.isReader ? (
          <div className={styles.sidebarSection}>
            <div className={styles.sidebarEyebrow}>Đọc tiếp gần đây</div>
            {personal.recentHistory.length > 0 ? (
              <ul className={styles.recentList}>
                {personal.recentHistory.map((item) => {
                  const targetHref =
                    item.bookAvailable && item.chapterAvailable && item.lastChapterSlug
                      ? `/books/${encodeURIComponent(item.bookSlug)}/chapters/${encodeURIComponent(item.lastChapterSlug)}`
                      : item.bookAvailable
                        ? `/books/${encodeURIComponent(item.bookSlug)}`
                        : '/account/history';

                  return (
                    <li key={item.bookId}>
                      <Link href={targetHref} className={styles.recentItem}>
                        <span className={styles.recentTitle}>{item.bookTitle}</span>
                        <span className={styles.recentMeta}>
                          {item.lastChapterNumber ? `Chương ${item.lastChapterNumber}` : item.authorName}
                        </span>
                      </Link>
                    </li>
                  );
                })}
              </ul>
            ) : (
              <div className={styles.sidebarCard}>
                <p className={styles.sidebarCardText}>
                  Bạn chưa có tiến độ đọc gần đây. Chọn một cuốn sách để bắt đầu nhé.
                </p>
                <Link href="/books" className={styles.sidebarCardLink}>
                  <Compass size={14} aria-hidden="true" />
                  <span>Khám phá kho sách</span>
                </Link>
              </div>
            )}
          </div>
        ) : (
          <div className={styles.sidebarCard}>
            <div className={styles.sidebarCardTitle}>
              <BookOpen size={15} aria-hidden="true" />
              <span>Lưu dấu trang đọc</span>
            </div>
            <p className={styles.sidebarCardText}>
              Đăng nhập để tự động lưu lịch sử đọc và xây dựng thư viện yêu thích của riêng bạn.
            </p>
            <Link href="/login" className={styles.sidebarCardLink}>
              <LogIn size={14} aria-hidden="true" />
              <span>Đăng nhập ngay</span>
              <ArrowRight size={13} aria-hidden="true" />
            </Link>
          </div>
        )}
      </div>
    </aside>
  );
}

export function MobilePersonalBar() {
  const pathname = usePathname() || '/';
  const isHistory = pathname === '/account/history';
  const isLibrary = pathname === '/account/bookshelf';

  return (
    <nav aria-label="Menu cá nhân nhanh" className={styles.mobilePersonalBar}>
      <Link
        href="/account/history"
        aria-current={isHistory ? 'page' : undefined}
        className={`${styles.mobilePersonalLink} ${isHistory ? styles.mobilePersonalLinkActive : ''}`}
      >
        <History size={16} aria-hidden="true" />
        <span>Lịch sử</span>
      </Link>
      <Link
        href="/account/bookshelf"
        aria-current={isLibrary ? 'page' : undefined}
        className={`${styles.mobilePersonalLink} ${isLibrary ? styles.mobilePersonalLinkActive : ''}`}
      >
        <BookMarked size={16} aria-hidden="true" />
        <span>Thư viện của bạn</span>
      </Link>
    </nav>
  );
}
