'use client';

import { useEffect, useState } from 'react';
import styles from './ThemeToggle.module.css';

const THEME_STORAGE_KEY = 'library_theme';
const THEME_EVENT_NAME = 'library-theme-change';

function CrescentMoonIcon({ size = 16 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="currentColor"
      aria-hidden="true"
    >
      <path d="M19.5 14.3A8.2 8.2 0 0 1 9.7 4.5a.75.75 0 0 0-.97-.88A9.5 9.5 0 1 0 20.38 15.27a.75.75 0 0 0-.88-.97Z" />
    </svg>
  );
}

function SunFilledIcon({ size = 16 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="currentColor"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      aria-hidden="true"
    >
      <circle cx="12" cy="12" r="4.5" stroke="none" />
      <line x1="12" y1="2.5" x2="12" y2="5" />
      <line x1="12" y1="19" x2="12" y2="21.5" />
      <line x1="2.5" y1="12" x2="5" y2="12" />
      <line x1="19" y1="12" x2="21.5" y2="12" />
      <line x1="5.3" y1="5.3" x2="7.1" y2="7.1" />
      <line x1="16.9" y1="16.9" x2="18.7" y2="18.7" />
      <line x1="18.7" y1="5.3" x2="16.9" y2="7.1" />
      <line x1="7.1" y1="16.9" x2="5.3" y2="18.7" />
    </svg>
  );
}

interface ThemeToggleProps {
  compact?: boolean;
}

export function ThemeToggle({ compact = false }: ThemeToggleProps) {
  const [theme, setTheme] = useState<'light' | 'dark'>('light');

  useEffect(() => {
    const syncFromDom = () => {
      const current = document.documentElement.getAttribute('data-theme');
      setTheme(current === 'dark' ? 'dark' : 'light');
    };
    syncFromDom();

    const onThemeEvent = (ev: Event) => {
      const detail = (ev as CustomEvent<'light' | 'dark'>).detail;
      if (detail === 'light' || detail === 'dark') {
        setTheme(detail);
      } else {
        syncFromDom();
      }
    };
    const onStorage = (ev: StorageEvent) => {
      if (ev.key === THEME_STORAGE_KEY && (ev.newValue === 'light' || ev.newValue === 'dark')) {
        document.documentElement.setAttribute('data-theme', ev.newValue);
        setTheme(ev.newValue);
      }
    };

    window.addEventListener(THEME_EVENT_NAME, onThemeEvent);
    window.addEventListener('storage', onStorage);
    return () => {
      window.removeEventListener(THEME_EVENT_NAME, onThemeEvent);
      window.removeEventListener('storage', onStorage);
    };
  }, []);

  function toggleTheme() {
    const next = theme === 'dark' ? 'light' : 'dark';
    setTheme(next);
    document.documentElement.setAttribute('data-theme', next);
    try {
      localStorage.setItem(THEME_STORAGE_KEY, next);
    } catch {
      // EX-25: Không gián đoạn trải nghiệm đọc khi localStorage bị chặn
    }
    window.dispatchEvent(new CustomEvent(THEME_EVENT_NAME, { detail: next }));
  }

  const isDark = theme === 'dark';

  const hintSize = compact ? 11 : 13;
  const thumbIconSize = compact ? 13 : 17;

  return (
    <button
      type="button"
      role="switch"
      aria-checked={isDark}
      onClick={toggleTheme}
      title={isDark ? 'Chuyển sang chế độ ban ngày' : 'Chuyển sang chế độ ban đêm'}
      aria-label={isDark ? 'Chế độ ban đêm đang bật — bấm để chuyển sang chế độ ban ngày' : 'Chế độ ban đêm đang tắt — bấm để bật chế độ ban đêm'}
      className={`${styles.switchButton} ${compact ? styles.switchButtonCompact : ''}`}
    >
      <span className={`${styles.track} ${compact ? styles.trackCompact : ''} ${isDark ? styles.trackDark : ''}`}>
        <span className={`${styles.trackHint} ${compact ? styles.trackHintCompact : ''}`}>
          <SunFilledIcon size={hintSize} />
        </span>
        <span className={`${styles.trackHint} ${compact ? styles.trackHintCompact : ''}`}>
          <CrescentMoonIcon size={hintSize} />
        </span>
        <span
          className={`${styles.thumb} ${compact ? styles.thumbCompact : ''} ${
            isDark ? (compact ? styles.thumbCompactDark : styles.thumbDark) : ''
          }`}
        >
          {isDark ? <CrescentMoonIcon size={thumbIconSize} /> : <SunFilledIcon size={thumbIconSize} />}
        </span>
      </span>
    </button>
  );
}
