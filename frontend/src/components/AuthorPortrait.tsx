'use client';

/* eslint-disable @next/next/no-img-element -- Plain <img> with referrerPolicy="no-referrer" keeps Wikimedia portraits browser-loaded with zero SSRF surface. */

import { useState } from 'react';
import { getAuthorInitials } from '@/lib/authors';
import styles from './AuthorPortrait.module.css';

export interface AuthorPortraitProps {
  name: string;
  portraitUrl?: string | null;
  variant?: 'card' | 'hero';
  className?: string;
}

export function AuthorPortrait({
  name,
  portraitUrl,
  variant = 'card',
  className,
}: AuthorPortraitProps) {
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const trimmedUrl = portraitUrl?.trim() || null;
  const showImage = Boolean(trimmedUrl && failedUrl !== trimmedUrl);
  const initials = getAuthorInitials(name);

  return (
    <div
      className={`${styles.frame} ${variant === 'hero' ? styles.hero : styles.card} ${className ?? ''}`.trim()}
    >
      {showImage && trimmedUrl ? (
        <img
          src={trimmedUrl}
          alt={`Chân dung tác giả ${name}`}
          referrerPolicy="no-referrer"
          loading="lazy"
          className={styles.image}
          onError={() => setFailedUrl(trimmedUrl)}
        />
      ) : (
        <div className={styles.fallback} role="img" aria-label={`Biểu tượng tác giả ${name}`}>
          <span className={styles.initials}>{initials}</span>
        </div>
      )}
    </div>
  );
}
