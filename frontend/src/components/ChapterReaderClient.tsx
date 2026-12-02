'use client';

import { ArrowLeft, ArrowRight, List, Minus, Plus } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import { upsertHistory } from '@/lib/account-client';
import { getSessionState } from '@/lib/auth-client';
import type { PublicChapterReadDto } from '@/lib/public-types';
import {
  DEFAULT_READING_FONT_SIZE,
  MAX_READING_FONT_SIZE,
  MIN_READING_FONT_SIZE,
  READING_FONT_SIZE_STEP,
  readStoredFontSize,
  saveStoredFontSize,
} from '@/lib/reading-prefs';
import { ThemeToggle } from './ThemeToggle';
import styles from './ChapterReaderClient.module.css';

interface ChapterReaderClientProps {
  chapter: PublicChapterReadDto;
  onChapterOpened?: (bookId: string, chapterId: string) => void;
}

/**
 * Reading Experience UI (Slice 07 — FR-02, BR-11, BR-13, EX-13, EX-25, NFR-03):
 * - Renders Plain text strictly as React text nodes (NEVER dangerouslySetInnerHTML -> XSS-safe)
 * - Full container width on desktop, Lora serif, 14–30px font size + Light/Dark saved in localStorage
 * - Prev / Quick Select / TOC / Next navigation restricted to Published chapters
 */
export function ChapterReaderClient({ chapter, onChapterOpened }: ChapterReaderClientProps) {
  const router = useRouter();
  const [fontSize, setFontSize] = useState(DEFAULT_READING_FONT_SIZE);
  const [storageWarning, setStorageWarning] = useState(false);
  const [historyWarning, setHistoryWarning] = useState(false);

  useEffect(() => {
    const stored = readStoredFontSize();
    setFontSize(stored.fontSize);
    if (stored.storageError) {
      setStorageWarning(true);
    }
  }, []);

  useEffect(() => {
    onChapterOpened?.(chapter.bookId, chapter.id);
    // Architecture v1.3 §2.3 & BR-12: Record reading history client-side after SSR render (Reader only, non-blocking)
    let active = true;
    getSessionState()
      .then((session) => {
        if (!active || session.status !== 'authenticated' || session.user?.role !== 'reader') {
          return;
        }
        return upsertHistory(chapter.bookId, chapter.id).catch(() => {
          if (active) setHistoryWarning(true);
        });
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [chapter.bookId, chapter.id, onChapterOpened]);

  function adjustFont(delta: number) {
    const result = saveStoredFontSize(fontSize + delta);
    setFontSize(result.fontSize);
    if (result.storageError) {
      setStorageWarning(true);
    }
  }

  function handleQuickSelect(e: React.ChangeEvent<HTMLSelectElement>) {
    const slug = e.target.value;
    if (slug && slug !== chapter.chapterSlug) {
      router.push(
        `/books/${encodeURIComponent(chapter.bookSlug)}/chapters/${encodeURIComponent(slug)}`,
      );
    }
  }

  // Split paragraphs by blank line(s); React renders every string safely as text nodes
  const paragraphs = chapter.content
    .split(/\n{2,}/)
    .map((p) => p.trim())
    .filter(Boolean);

  const navBar = (label: string) => (
    <nav aria-label={label} className={styles.chapterNav}>
      {chapter.previousChapter ? (
        <Link
          href={`/books/${encodeURIComponent(chapter.bookSlug)}/chapters/${encodeURIComponent(chapter.previousChapter.chapterSlug)}`}
          className={styles.toolBtn}
        >
          <ArrowLeft size={16} aria-hidden="true" />
          <span>Chương trước</span>
        </Link>
      ) : (
        <button
          type="button"
          disabled
          title={copy.ui_copy.exceptions['EX-13']}
          className={styles.toolBtn}
        >
          <ArrowLeft size={16} aria-hidden="true" />
          <span>Chương trước</span>
        </button>
      )}

      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap', flex: '1 1 220px', justifyContent: 'center' }}>
        <label htmlFor={`chapter-jump-${label}`} className="sr-only">
          Chọn nhanh chương
        </label>
        <select
          id={`chapter-jump-${label}`}
          value={chapter.chapterSlug}
          onChange={handleQuickSelect}
          className={styles.chapterSelect}
        >
          {chapter.tocChapters.map((item) => (
            <option key={item.chapterSlug} value={item.chapterSlug}>
              Chương {item.chapterNumber}: {item.title}
            </option>
          ))}
        </select>

        <Link
          href={`/books/${encodeURIComponent(chapter.bookSlug)}#toc`}
          className={styles.toolBtn}
        >
          <List size={16} aria-hidden="true" />
          <span>Mục lục</span>
        </Link>
      </div>

      {chapter.nextChapter ? (
        <Link
          href={`/books/${encodeURIComponent(chapter.bookSlug)}/chapters/${encodeURIComponent(chapter.nextChapter.chapterSlug)}`}
          className={styles.toolBtn}
        >
          <span>Chương sau</span>
          <ArrowRight size={16} aria-hidden="true" />
        </Link>
      ) : (
        <button
          type="button"
          disabled
          title={copy.ui_copy.exceptions['EX-13']}
          className={styles.toolBtn}
        >
          <span>Chương sau</span>
          <ArrowRight size={16} aria-hidden="true" />
        </button>
      )}
    </nav>
  );

  return (
    <div className={styles.readerSurface}>
      {/* Compact Reading Preferences Toolbar (BR-13) */}
      <div className={styles.toolbar} role="region" aria-label="Tùy chỉnh hiển thị đọc">
        <div className={styles.fontControls}>
          <button
            type="button"
            onClick={() => adjustFont(-READING_FONT_SIZE_STEP)}
            disabled={fontSize <= MIN_READING_FONT_SIZE}
            aria-label="Giảm cỡ chữ"
            className={styles.toolBtn}
          >
            <Minus size={14} aria-hidden="true" />
            <span>A−</span>
          </button>
          <span className={styles.fontReadout} aria-live="polite">
            {fontSize}px
          </span>
          <button
            type="button"
            onClick={() => adjustFont(READING_FONT_SIZE_STEP)}
            disabled={fontSize >= MAX_READING_FONT_SIZE}
            aria-label="Tăng cỡ chữ"
            className={styles.toolBtn}
          >
            <span>A+</span>
            <Plus size={14} aria-hidden="true" />
          </button>
        </div>

        <ThemeToggle />
      </div>

      {storageWarning && (
        <div role="status" className={styles.notice}>
          {copy.ui_copy.exceptions['EX-25']}
        </div>
      )}

      {historyWarning && (
        <div role="status" className={styles.notice}>
          Chưa lưu được tiến độ đọc lên máy chủ — bạn vẫn có thể tiếp tục đọc bình thường.
        </div>
      )}

      <article className={styles.article}>
        <header className={styles.chapterHeader}>
          <p className={styles.bookKicker}>
            <Link href={`/books/${encodeURIComponent(chapter.bookSlug)}`}>
              {chapter.bookTitle}
            </Link>
            {' · '}
            {chapter.authorName}
          </p>
          <h1>
            Chương {chapter.chapterNumber}: {chapter.title}
          </h1>
        </header>

        <div className={styles.chapterBody} style={{ fontSize: `${fontSize}px` }}>
          {paragraphs.length > 0 ? (
            paragraphs.map((paragraph, index) => (
              <p key={index} className={styles.paragraph}>
                {paragraph}
              </p>
            ))
          ) : (
            <p className={styles.paragraph}>{chapter.content}</p>
          )}
        </div>
      </article>

      {navBar('Điều hướng chương cuối trang')}
    </div>
  );
}
