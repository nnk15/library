'use client';

import { useEffect, useRef, useState, type RefObject } from 'react';
import { chapterProgress, chapterScrollTarget } from './reading-prefs';
import { getChapterPosition, saveChapterPosition } from './reading-pro-client';

type PositionMode = 'reader' | 'guest' | 'disabled' | 'loading';

function scrollGeometry(element: HTMLElement) {
  const rect = element.getBoundingClientRect();
  const inset = Math.min(100, window.innerHeight * 0.2);
  return {
    start: Math.max(0, rect.top + window.scrollY - inset),
    travel: Math.max(0, rect.height - window.innerHeight + inset * 2),
  };
}

export function useChapterPosition(
  chapterId: string, bodyRef: RefObject<HTMLElement | null>, mode: PositionMode, settingsReady: boolean,
) {
  const [percentage, setPercentage] = useState(0);
  const [syncError, setSyncError] = useState(false);
  const hasScrolled = useRef(false);

  useEffect(() => {
    if (!settingsReady) return;
    function trackInteraction() { hasScrolled.current = true; }
    function trackPosition() {
      const body = bodyRef.current;
      if (!body) return;
      const { start, travel } = scrollGeometry(body);
      setPercentage(chapterProgress(window.scrollY, start, travel));
    }
    function trackKey(event: KeyboardEvent) {
      if (['ArrowDown', 'ArrowUp', 'PageDown', 'PageUp', 'Home', 'End', ' '].includes(event.key)) trackInteraction();
    }
    window.addEventListener('wheel', trackInteraction, { passive: true });
    window.addEventListener('touchmove', trackInteraction, { passive: true });
    window.addEventListener('keydown', trackKey);
    window.addEventListener('scroll', trackPosition, { passive: true });
    window.addEventListener('resize', trackPosition);
    trackPosition();
    return () => {
      window.removeEventListener('wheel', trackInteraction);
      window.removeEventListener('touchmove', trackInteraction);
      window.removeEventListener('keydown', trackKey);
      window.removeEventListener('scroll', trackPosition);
      window.removeEventListener('resize', trackPosition);
    };
  }, [bodyRef, settingsReady]);

  useEffect(() => {
    if (!settingsReady || mode === 'loading' || mode === 'disabled') return;
    const storageKey = `library_guest_chapter_position_${chapterId}`;
    let active = true;
    let restored = false;
    let acknowledged = -1;
    let pending: number | null = null;
    let timer = 0;

    async function restore() {
      try {
        const saved = mode === 'reader' ? await getChapterPosition(chapterId) : Number(localStorage.getItem(storageKey));
        await document.fonts?.ready;
        if (!active) return;
        const body = bodyRef.current;
        if (body && saved > 0 && saved <= 100 && !location.hash && !hasScrolled.current && window.scrollY < 8) {
          const { start, travel } = scrollGeometry(body);
          window.scrollTo({ top: chapterScrollTarget(saved, start, travel), behavior: 'instant' });
        }
        acknowledged = Number.isFinite(saved) ? saved : 0;
      } catch {
        if (active && mode === 'reader') setSyncError(true);
      } finally {
        restored = true;
      }
    }

    function flush() {
      window.clearTimeout(timer);
      if (pending === null || pending === acknowledged) return;
      const value = pending;
      pending = null;
      acknowledged = value;
      if (mode === 'guest') {
        try { localStorage.setItem(storageKey, String(value)); } catch { /* Reading can continue without storage. */ }
        return;
      }
      void saveChapterPosition(chapterId, value).then(() => {
        if (active) setSyncError(false);
      }).catch(() => {
        if (acknowledged === value) acknowledged = -1;
        if (active) setSyncError(true);
      });
    }

    function schedule() {
      const body = bodyRef.current;
      if (!restored || !body) return;
      const { start, travel } = scrollGeometry(body);
      pending = chapterProgress(window.scrollY, start, travel);
      window.clearTimeout(timer);
      timer = window.setTimeout(flush, 550);
    }

    function flushWhenHidden() { if (document.visibilityState === 'hidden') flush(); }
    void restore();
    window.addEventListener('scroll', schedule, { passive: true });
    window.addEventListener('pagehide', flush);
    document.addEventListener('visibilitychange', flushWhenHidden);
    return () => {
      active = false;
      window.removeEventListener('scroll', schedule);
      window.removeEventListener('pagehide', flush);
      document.removeEventListener('visibilitychange', flushWhenHidden);
      flush();
    };
  }, [bodyRef, chapterId, mode, settingsReady]);

  return { percentage, syncError };
}
