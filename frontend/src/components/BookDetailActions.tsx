'use client';

import { Bookmark, BookmarkCheck, BookOpen, PlayCircle } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useRef, useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import {
  addBookmark,
  getBookmarkStatus,
  removeBookmark,
  resolveResumeReading,
  type ResumeReadingDto,
} from '@/lib/account-client';
import { ApiClientError } from '@/lib/api-client';
import { apiMutate, getSessionState } from '@/lib/auth-client';
import { planResumeNavigation, saveResumeNotice } from '@/lib/resume-notice';
import styles from './AdminShell.module.css';

interface BookDetailActionsProps {
  bookId: string;
  bookSlug: string;
  firstChapterSlug: string | null;
}

export function BookDetailActions({
  bookId,
  bookSlug,
  firstChapterSlug,
}: BookDetailActionsProps) {
  const router = useRouter();
  const [role, setRole] = useState<'guest' | 'reader' | 'admin'>('guest');
  const [bookmarked, setBookmarked] = useState(false);
  const [resume, setResume] = useState<ResumeReadingDto | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const countedBook = useRef<string | null>(null);

  useEffect(() => {
    if (countedBook.current === bookSlug) return;
    countedBook.current = bookSlug;
    void apiMutate<void>('/api/v1/books/' + encodeURIComponent(bookSlug) + '/views').catch(() => {});
  }, [bookSlug]);

  useEffect(() => {
    let active = true;
    getSessionState().then(async (session) => {
      if (!active) return;
      if (session.status !== 'authenticated' || !session.user) {
        setRole('guest');
        return;
      }
      setRole(session.user.role);
      if (session.user.role === 'reader') {
        const [bm, res] = await Promise.all([
          getBookmarkStatus(bookId).catch(() => false),
          resolveResumeReading(bookId).catch(() => null),
        ]);
        if (!active) return;
        setBookmarked(bm);
        setResume(res);
      }
    });
    return () => {
      active = false;
    };
  }, [bookId]);

  async function handleToggleBookmark() {
    setError(null);
    setNotice(null);
    if (role === 'guest') {
      router.push(`/login?next=${encodeURIComponent(`/books/${bookSlug}`)}`);
      return;
    }
    if (role !== 'reader') return;

    setBusy(true);
    try {
      if (bookmarked) {
        await removeBookmark(bookId);
        setBookmarked(false);
        setNotice(copy.ui_copy.toasts.unbookmarked);
      } else {
        await addBookmark(bookId);
        setBookmarked(true);
        setNotice(copy.ui_copy.toasts.bookmarked);
      }
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể cập nhật tủ sách lúc này.');
    } finally {
      setBusy(false);
    }
  }

  async function handleResume() {
    setError(null);
    setNotice(null);
    try {
      const fresh = await resolveResumeReading(bookId);
      setResume(fresh);
      const plan = planResumeNavigation(fresh, `/books/${bookSlug}`, {
        chapterUnavailable: copy.ui_copy.exceptions['EX-12'],
        bookUnavailable: copy.ui_copy.exceptions['EX-11'],
      });
      if (plan.action === 'navigate' && plan.url) {
        if (plan.notice) {
          saveResumeNotice(plan.notice, plan.url);
        }
        router.push(plan.url);
      } else if (plan.notice) {
        setNotice(plan.notice);
      }
    } catch {
      setError('Không thể tải tiến độ đọc lúc này.');
    }
  }

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)', marginTop: 'var(--space-2)' }}>
      <div style={{ display: 'flex', gap: 'var(--space-3)', flexWrap: 'wrap' }}>
        {role === 'reader' && resume && (resume.status === 'READY' || resume.status === 'CHAPTER_UNAVAILABLE') && (
          <button type="button" onClick={handleResume} className={styles.btnPrimary}>
            <PlayCircle size={18} aria-hidden="true" />
            <span>{copy.ui_copy.cta.continue_reading}</span>
          </button>
        )}

        {firstChapterSlug && (
          <Link
            href={`/books/${encodeURIComponent(bookSlug)}/chapters/${encodeURIComponent(firstChapterSlug)}`}
            className={
              role === 'reader' && resume?.status === 'READY'
                ? styles.btnSecondary
                : styles.btnPrimary
            }
          >
            <BookOpen size={18} aria-hidden="true" />
            <span>{copy.ui_copy.cta.read_from_start}</span>
          </Link>
        )}

        {role !== 'admin' && (
          <button
            type="button"
            disabled={busy}
            onClick={handleToggleBookmark}
            className={styles.btnSecondary}
          >
            {bookmarked ? (
              <>
                <BookmarkCheck size={18} aria-hidden="true" />
                <span>{copy.ui_copy.cta.bookmark_remove}</span>
              </>
            ) : (
              <>
                <Bookmark size={18} aria-hidden="true" />
                <span>{copy.ui_copy.cta.bookmark_add}</span>
              </>
            )}
          </button>
        )}
      </div>

      {notice && (
        <div role="status" aria-live="polite" className={`${styles.alert} ${styles.alertSuccess}`} style={{ marginBottom: 0 }}>
          <span>{notice}</span>
        </div>
      )}
      {error && (
        <div role="alert" className={`${styles.alert} ${styles.alertError}`} style={{ marginBottom: 0 }}>
          <span>{error}</span>
        </div>
      )}
    </div>
  );
}
