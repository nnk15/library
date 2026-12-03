'use client';

import { ArrowRight, BookOpen } from 'lucide-react';
import Link from 'next/link';
import { useMemo, useState } from 'react';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import { BookCover } from './BookCover';
import styles from './TopBooksSidebar.module.css';

export type TopPeriod = 'day' | 'week' | 'all';

interface TopBooksSidebarProps {
  featuredBooks: PublicBookSummaryDto[];
  latestBooks: PublicBookSummaryDto[];
}

const PERIOD_TABS: Array<{ id: TopPeriod; label: string }> = [
  { id: 'day', label: 'Ngày' },
  { id: 'week', label: 'Tuần' },
  { id: 'all', label: 'All' },
];

const MAX_ITEMS = 6;

function parseTimestamp(iso: string | null): number {
  if (!iso) return 0;
  const ts = Date.parse(iso);
  return Number.isFinite(ts) ? ts : 0;
}

function deduplicateBooks(lists: PublicBookSummaryDto[][]): PublicBookSummaryDto[] {
  const seen = new Set<string>();
  const result: PublicBookSummaryDto[] = [];
  for (const list of lists) {
    for (const book of list) {
      if (!seen.has(book.id)) {
        seen.add(book.id);
        result.push(book);
      }
    }
  }
  return result;
}

export function TopBooksSidebar({ featuredBooks, latestBooks }: TopBooksSidebarProps) {
  const [period, setPeriod] = useState<TopPeriod>('day');

  const rankings = useMemo(() => {
    const pool = deduplicateBooks([featuredBooks, latestBooks]);

    // Ngày: ưu tiên tác phẩm vừa cập nhật gần nhất
    const dayList = [...pool]
      .sort((a, b) => {
        const diffTime = parseTimestamp(b.latestChapterAt) - parseTimestamp(a.latestChapterAt);
        if (diffTime !== 0) return diffTime;
        if (a.featured !== b.featured) return a.featured ? -1 : 1;
        return b.publishedChapterCount - a.publishedChapterCount;
      })
      .slice(0, MAX_ITEMS);

    // Tuần: ưu tiên tác phẩm nổi bật kết hợp cập nhật gần đây & số chương
    const weekList = [...pool]
      .sort((a, b) => {
        if (a.featured !== b.featured) return a.featured ? -1 : 1;
        const diffTime = parseTimestamp(b.latestChapterAt) - parseTimestamp(a.latestChapterAt);
        if (diffTime !== 0) return diffTime;
        return b.publishedChapterCount - a.publishedChapterCount;
      })
      .slice(0, MAX_ITEMS);

    // All: ưu tiên tác phẩm đồ sộ nhiều chương nhất kết hợp nổi bật
    const allList = [...pool]
      .sort((a, b) => {
        if (b.publishedChapterCount !== a.publishedChapterCount) {
          return b.publishedChapterCount - a.publishedChapterCount;
        }
        if (a.featured !== b.featured) return a.featured ? -1 : 1;
        return a.title.localeCompare(b.title, 'vi');
      })
      .slice(0, MAX_ITEMS);

    return {
      day: dayList,
      week: weekList,
      all: allList,
    };
  }, [featuredBooks, latestBooks]);

  const activeItems = rankings[period];

  return (
    <section className={styles.widget} aria-labelledby="top-books-heading">
      <div className={styles.header}>
        <span className={styles.accentBar} aria-hidden="true" />
        <div className={styles.titleGroup}>
          <h2 id="top-books-heading" className={styles.title}>
            Top sách
          </h2>
          <p className={styles.subtitle}>Top theo lượt đọc</p>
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
                        {book.publishedChapterCount} chương · {book.language.toUpperCase()}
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
