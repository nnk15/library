'use client';

import { ArrowRight, BookOpen } from 'lucide-react';
import Link from 'next/link';
import { useState } from 'react';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import { BookCover } from './BookCover';
import styles from './TopBooksSidebar.module.css';

export type TopPeriod = 'day' | 'week' | 'all';

interface TopBooksSidebarProps {
  rankings: Record<TopPeriod, PublicBookSummaryDto[]>;
}

const PERIOD_TABS: Array<{ id: TopPeriod; label: string }> = [
  { id: 'day', label: 'Ngày' },
  { id: 'week', label: 'Tuần' },
  { id: 'all', label: 'Tất cả' },
];

export function TopBooksSidebar({ rankings }: TopBooksSidebarProps) {
  const [period, setPeriod] = useState<TopPeriod>('day');
  const activeItems = rankings[period].slice(0, 6);

  return (
    <section className={styles.widget} aria-labelledby="top-books-heading">
      <div className={styles.header}>
        <span className={styles.accentBar} aria-hidden="true" />
        <div className={styles.titleGroup}>
          <h2 id="top-books-heading" className={styles.title}>
            Top sách
          </h2>
          <p className={styles.subtitle}>Top theo lượt xem</p>
        </div>
      </div>

      <div className={styles.card}>
        <div className={styles.tabs} role="tablist" aria-label="Chọn thời gian xếp hạng">
          {PERIOD_TABS.map((tab) => {
            const isActive = period === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={isActive}
                onClick={() => setPeriod(tab.id)}
                className={`${styles.tabBtn} ${isActive ? styles.tabBtnActive : ''}`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>

        {activeItems.length === 0 ? (
          <div className={styles.empty}>
            <BookOpen size={20} aria-hidden="true" />
            <span>Chưa có dữ liệu xếp hạng.</span>
          </div>
        ) : (
          <ol className={styles.list}>
            {activeItems.map((book, idx) => {
              const rank = idx + 1;
              const rankClass =
                rank === 1
                  ? styles.rank1
                  : rank === 2
                    ? styles.rank2
                    : rank === 3
                      ? styles.rank3
                      : styles.rankOther;
              const views = book.viewCount ?? 0;

              return (
                <li key={book.id}>
                  <Link
                    href={`/books/${encodeURIComponent(book.slug)}`}
                    className={styles.item}
                  >
                    <span className={`${styles.rank} ${rankClass}`}>
                      {String(rank).padStart(2, '0')}
                    </span>

                    <div className={styles.coverWrap}>
                      <BookCover
                        title={book.title}
                        authorName={book.authorName}
                        language={book.language}
                        coverImageUrl={book.coverImageUrl}
                        variant="thumb"
                        className={styles.coverThumb}
                      />
                    </div>

                    <div className={styles.info}>
                      <span className={styles.bookTitle}>{book.title}</span>
                      <span className={styles.bookAuthor}>{book.authorName}</span>
                      <span className={styles.bookMeta}>
                        {views > 0
                          ? `${views.toLocaleString('vi-VN')} lượt xem`
                          : `${book.publishedChapterCount} chương${book.featured ? ' · Nổi bật' : ''}`}
                      </span>
                    </div>
                  </Link>
                </li>
              );
            })}
          </ol>
        )}

        <div className={styles.footer}>
          <Link href="/books?sort=featured" className={styles.footerLink}>
            <span>Xem thêm bảng xếp hạng</span>
            <ArrowRight size={13} aria-hidden="true" />
          </Link>
        </div>
      </div>
    </section>
  );
}
