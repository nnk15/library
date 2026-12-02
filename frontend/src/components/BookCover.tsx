'use client';

/* eslint-disable @next/next/no-img-element -- Intentional plain <img> with referrerPolicy="no-referrer" so external HTTPS covers are never server-fetched (NFR-03 SSRF prevention). */

import { useState } from 'react';
import type { BookLanguage } from '@/lib/book-schemas';
import styles from './BookCover.module.css';

export interface BookCoverProps {
  title: string;
  authorName?: string | null;
  language?: BookLanguage;
  coverImageUrl?: string | null;
  variant?: 'card' | 'thumb' | 'preview';
  className?: string;
  onImageError?: (failedUrl: string) => void;
}

/**
 * Shared 2:3 Book Cover with Literary Typography Fallback (CMP-22, EX-18).
 * - Fixed 2:3 aspect ratio prevents Cumulative Layout Shift (CLS <= 0.1).
 * - Renders external HTTPS and local /api/v1/media/covers/* images directly in browser.
 * - Automatically displays the framed Lora typography fallback when missing or broken.
 */
export function BookCover({
  title,
  authorName,
  language = 'vi',
  coverImageUrl,
  variant = 'card',
  className,
  onImageError,
}: BookCoverProps) {
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const trimmedUrl = coverImageUrl?.trim() || null;
  const showImage = Boolean(trimmedUrl && failedUrl !== trimmedUrl);
  const displayTitle = title.trim() || 'Chưa có tiêu đề';
  const displayAuthor = authorName?.trim() || 'Khuyết danh';

  const sizeClass =
    variant === 'thumb'
      ? styles.thumb
      : variant === 'preview'
        ? styles.preview
        : '';

  return (
    <div className={`${styles.frame} ${sizeClass} ${className ?? ''}`.trim()}>
      {showImage && trimmedUrl ? (
        <img
          src={trimmedUrl}
          alt={`Ảnh bìa sách ${displayTitle}`}
          referrerPolicy="no-referrer"
          loading="lazy"
          className={styles.image}
          onError={() => {
            setFailedUrl(trimmedUrl);
            onImageError?.(trimmedUrl);
          }}
        />
      ) : (
        <div
          className={styles.fallback}
          role="img"
          aria-label={`Bìa mặc định của sách ${displayTitle} — ${displayAuthor}`}
        >
          <div className={styles.fallbackInner}>
            <span className={styles.langTag}>{language.toUpperCase()}</span>
            <div className={styles.titleGroup}>
              <span className={styles.fallbackTitle}>{displayTitle}</span>
              <span className={styles.fallbackAuthor}>{displayAuthor}</span>
            </div>
            <span className={styles.brandMark}>LIBRARY</span>
          </div>
        </div>
      )}
    </div>
  );
}
