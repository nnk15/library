'use client';

import { ArrowLeft, ArrowRight, BookOpen, List, Minus, Plus, SlidersHorizontal } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useRef, useState, type MouseEvent } from 'react';
import copy from '@/content/pages-and-copy.json';
import { upsertHistory } from '@/lib/account-client';
import { getSessionState } from '@/lib/auth-client';
import type { PublicChapterReadDto, PublicChapterNavDto } from '@/lib/public-types';
import { saveOfflineChapter } from '@/lib/reader-offline';
import {
  chapterArrowDirection,
  clampFontSize,
  DEFAULT_READING_SETTINGS,
  MAX_READING_FONT_SIZE,
  MIN_READING_FONT_SIZE,
  readReadingSettings,
  READING_FONT_SIZE_STEP,
  saveReadingSettings,
  type ReadingSettings,
} from '@/lib/reading-prefs';
import { chapterHref } from '@/lib/reading-pro-client';
import { useChapterPosition } from '@/lib/use-chapter-position';
import { ChapterAnnotations } from './ChapterAnnotations';
import { ChapterSpeechControls } from './ChapterSpeechControls';
import { ThemeToggle } from './ThemeToggle';
import styles from './ChapterReaderClient.module.css';

interface ChapterReaderClientProps {
  chapter: PublicChapterReadDto;
  onChapterOpened?: (bookId: string, chapterId: string) => void;
}

const INTERACTIVE_TARGETS = [
  'a[href]', 'button', 'input', 'select', 'textarea', 'summary', 'audio[controls]', 'video[controls]',
  '[contenteditable]:not([contenteditable="false"])', '[role="button"]', '[role="textbox"]',
  '[role="slider"]', '[role="listbox"]', '[role="combobox"]', '[role="dialog"]', '[tabindex]:not([tabindex="-1"])',
].join(',');

export function ChapterReaderClient({ chapter, onChapterOpened }: ChapterReaderClientProps) {
  const router = useRouter();
  const bodyRef = useRef<HTMLDivElement>(null);
  const [settings, setSettings] = useState(DEFAULT_READING_SETTINGS);
  const [settingsReady, setSettingsReady] = useState(false);
  const [storageWarning, setStorageWarning] = useState(false);
  const [historyWarning, setHistoryWarning] = useState(false);
  const [mode, setMode] = useState<'loading' | 'reader' | 'guest' | 'disabled'>('loading');
  const [savedOffline, setSavedOffline] = useState(false);
  const { percentage, syncError } = useChapterPosition(chapter.id, bodyRef, mode, settingsReady);
  const currentHref = chapterHref(chapter.bookSlug, chapter.chapterSlug);
  const previousHref = chapter.previousChapter ? chapterHref(chapter.bookSlug, chapter.previousChapter.chapterSlug) : null;
  const nextHref = chapter.nextChapter ? chapterHref(chapter.bookSlug, chapter.nextChapter.chapterSlug) : null;

  useEffect(() => {
    const stored = readReadingSettings();
    setSettings(stored.settings);
    setStorageWarning(stored.storageError);
    setSettingsReady(true);
  }, []);

  useEffect(() => {
    onChapterOpened?.(chapter.bookId, chapter.id);
    let active = true;
    void getSessionState().then((session) => {
      if (!active) return;
      if (session.status === 'authenticated' && session.user?.role === 'reader') {
        setMode('reader');
        void upsertHistory(chapter.bookId, chapter.id).catch(() => {
          if (active) setHistoryWarning(true);
        });
      } else {
        setMode(session.status === 'guest' ? 'guest' : 'disabled');
      }
    });
    return () => { active = false; };
  }, [chapter.bookId, chapter.id, onChapterOpened]);

  useEffect(() => {
    let active = true;
    function cacheChapter() {
      void saveOfflineChapter(chapter.bookSlug, chapter.chapterSlug).then((saved) => {
        if (active) setSavedOffline(saved);
      }).catch(() => {});
    }
    cacheChapter();
    window.addEventListener('online', cacheChapter);
    return () => {
      active = false;
      window.removeEventListener('online', cacheChapter);
    };
  }, [chapter.bookSlug, chapter.chapterSlug]);

  useEffect(() => {
    function onArrow(event: KeyboardEvent) {
      const target = event.target instanceof Element ? event.target : null;
      const selected = window.getSelection()?.isCollapsed === false;
      const direction = chapterArrowDirection(event, Boolean(target?.closest(INTERACTIVE_TARGETS)), selected);
      const href = direction === 'previousChapter' ? previousHref : direction === 'nextChapter' ? nextHref : null;
      if (!href) return;
      event.preventDefault();
      if (navigator.onLine) router.push(href);
      else location.assign(href);
    }
    window.addEventListener('keydown', onArrow);
    return () => window.removeEventListener('keydown', onArrow);
  }, [nextHref, previousHref, router]);

  function updateSettings(change: Partial<ReadingSettings>) {
    const next = { ...settings, ...change };
    setSettings(next);
    if (!saveReadingSettings(next)) setStorageWarning(true);
  }

  function navigate(href: string) {
    if (navigator.onLine) router.push(href);
    else location.assign(href);
  }

  function offlineNavigation(event: MouseEvent<HTMLAnchorElement>, href: string) {
    if (!navigator.onLine && event.button === 0 && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey) {
      event.preventDefault();
      location.assign(href);
    }
  }

  function navButton(item: PublicChapterNavDto | null, direction: 'previous' | 'next') {
    const left = direction === 'previous';
    const content = (
      <>
        {left && <ArrowLeft size={16} aria-hidden="true" />}
        <span>{left ? 'Chương trước' : 'Chương sau'}</span>
        {!left && <ArrowRight size={16} aria-hidden="true" />}
      </>
    );
    if (!item) {
      return <button type="button" className={styles.toolBtn} title={copy.ui_copy.exceptions['EX-13']} disabled>{content}</button>;
    }
    const href = chapterHref(chapter.bookSlug, item.chapterSlug);
    return <Link href={href} className={styles.toolBtn} onClick={(event) => offlineNavigation(event, href)}>{content}</Link>;
  }

  return (
    <div data-library-chapter-ready="true" className={styles.readerSurface} data-reader-theme={settings.theme} data-reading-width={settings.width}>
      <div className={styles.toolbar} role="region" aria-label="Tùy chỉnh hiển thị đọc">
        <div className={styles.fontControls}>
          <button type="button" onClick={() => updateSettings({ fontSize: clampFontSize(settings.fontSize - READING_FONT_SIZE_STEP) })} disabled={settings.fontSize <= MIN_READING_FONT_SIZE} aria-label="Giảm cỡ chữ" className={styles.toolBtn}>
            <Minus size={14} aria-hidden="true" /> A−
          </button>
          <span className={styles.fontReadout} aria-live="polite">{settings.fontSize}px</span>
          <button type="button" onClick={() => updateSettings({ fontSize: clampFontSize(settings.fontSize + READING_FONT_SIZE_STEP) })} disabled={settings.fontSize >= MAX_READING_FONT_SIZE} aria-label="Tăng cỡ chữ" className={styles.toolBtn}>
            A+ <Plus size={14} aria-hidden="true" />
          </button>
        </div>
        <div className={styles.readerActions}>
          <button type="button" className={styles.toolBtn} aria-pressed={settings.theme === 'sepia'} onClick={() => updateSettings({ theme: settings.theme === 'sepia' ? 'system' : 'sepia' })}>Sepia</button>
          {settings.theme === 'system' && <ThemeToggle />}
          <a className={styles.toolBtn} href="/offline" title={savedOffline ? 'Chương này đã được lưu ngoại tuyến' : undefined}>
            <BookOpen size={16} aria-hidden="true" /> Chương đã lưu
          </a>
          {mode === 'reader' && <Link className={styles.toolBtn} href="/account/notes">Ghi chú</Link>}
        </div>
        <details className={styles.readingSettings}>
          <summary><SlidersHorizontal size={16} aria-hidden="true" /> Kiểu trình bày</summary>
          <div className={styles.settingsGrid}>
            <label>Kiểu chữ
              <select value={settings.font} onChange={(event) => updateSettings({ font: event.target.value as ReadingSettings['font'] })}>
                <option value="serif">Serif</option>
                <option value="sans">Sans-serif</option>
              </select>
            </label>
            <label>Giãn dòng
              <select value={settings.lineHeight} onChange={(event) => updateSettings({ lineHeight: Number(event.target.value) })}>
                {[1.5, 1.8, 2, 2.2].map((value) => <option value={value} key={value}>{value}</option>)}
              </select>
            </label>
            <label>Độ rộng cột
              <select value={settings.width} onChange={(event) => updateSettings({ width: event.target.value as ReadingSettings['width'] })}>
                <option value="narrow">Hẹp</option>
                <option value="normal">Vừa</option>
                <option value="wide">Rộng</option>
              </select>
            </label>
          </div>
        </details>
        <ChapterSpeechControls
          chapterId={chapter.id} currentHref={currentHref} nextHref={nextHref}
          content={chapter.content} language={chapter.language} rate={settings.speechRate}
          autoNext={settings.autoNext} ready={settingsReady} onRateChange={(speechRate) => updateSettings({ speechRate })}
          onAutoNextChange={(autoNext) => updateSettings({ autoNext })} onNext={navigate}
        />
      </div>

      {storageWarning && <div role="status" className={styles.notice}>{copy.ui_copy.exceptions['EX-25']}</div>}
      {historyWarning && <div role="status" className={styles.notice}>Chưa lưu được lịch sử đọc lên máy chủ.</div>}
      {syncError && <div role="status" className={styles.notice}>Chưa đồng bộ được vị trí đọc.</div>}

      <div className={styles.progress}>
        <progress aria-label="Tiến độ đọc chương" value={percentage} max={100} />
        <span aria-hidden="true">{Math.round(percentage)}%</span>
      </div>

      <article className={styles.article}>
        <header className={styles.chapterHeader}>
          <p className={styles.bookKicker}>
            <Link href={`/books/${encodeURIComponent(chapter.bookSlug)}`}>{chapter.bookTitle}</Link>
            {' · '}{chapter.authorName}
          </p>
          <h1>Chương {chapter.chapterNumber}: {chapter.title}</h1>
        </header>
        <ChapterAnnotations chapter={chapter} bodyRef={bodyRef} reader={mode === 'reader'} guest={mode === 'guest'} font={settings.font} fontSize={settings.fontSize} lineHeight={settings.lineHeight} />
      </article>

      <nav aria-label="Điều hướng chương cuối trang" className={styles.chapterNav}>
        {navButton(chapter.previousChapter, 'previous')}
        <div className={styles.jumpControls}>
          <label htmlFor="chapter-jump" className="sr-only">Chọn nhanh chương</label>
          <select id="chapter-jump" className={styles.chapterSelect} value={chapter.chapterSlug} onChange={(event) => {
            if (event.target.value !== chapter.chapterSlug) navigate(chapterHref(chapter.bookSlug, event.target.value));
          }}>
            {chapter.tocChapters.map((item) => <option key={item.chapterSlug} value={item.chapterSlug}>Chương {item.chapterNumber}: {item.title}</option>)}
          </select>
          <Link className={styles.toolBtn} href={`/books/${encodeURIComponent(chapter.bookSlug)}#toc`}><List size={16} aria-hidden="true" /> Mục lục</Link>
        </div>
        {navButton(chapter.nextChapter, 'next')}
      </nav>
    </div>
  );
}
