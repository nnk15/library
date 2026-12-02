import Link from 'next/link';
import { READING_STATUS_LABELS } from '@/lib/book-schemas';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import { BookCover } from './BookCover';
import styles from './BookCard.module.css';

interface BookCardProps {
  book: PublicBookSummaryDto;
}

export function BookCard({ book }: BookCardProps) {
  return (
    <Link href={`/books/${encodeURIComponent(book.slug)}`} className={styles.card}>
      <div className={styles.coverWrap}>
        <BookCover
          title={book.title}
          authorName={book.authorName}
          language={book.language}
          coverImageUrl={book.coverImageUrl}
          variant="card"
        />
      </div>
      <div className={styles.body}>
        <h3 className={styles.title}>{book.title}</h3>
        <p className={styles.author}>{book.authorName}</p>
        <div className={styles.meta}>
          <span className={styles.langBadge}>{book.language}</span>
          <span className={styles.statusBadge}>{READING_STATUS_LABELS[book.readingStatus]}</span>
          <span className={styles.chapterBadge}>{book.publishedChapterCount} chương</span>
        </div>
      </div>
    </Link>
  );
}
