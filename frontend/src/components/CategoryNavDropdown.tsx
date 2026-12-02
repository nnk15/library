'use client';

import { ChevronDown, FolderTree } from 'lucide-react';
import Link from 'next/link';
import { useEffect, useId, useRef, useState } from 'react';
import { listPublicCategories, type PublicCategoryDto } from '@/lib/category-client';
import styles from './PublicShell.module.css';

export function CategoryNavDropdown({ mobile = false }: { mobile?: boolean }) {
  const panelId = useId();
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);
  const [status, setStatus] = useState<'idle' | 'loading' | 'ready' | 'error'>('idle');
  const [categories, setCategories] = useState<PublicCategoryDto[]>([]);

  async function loadCategories() {
    setStatus('loading');
    try {
      setCategories(await listPublicCategories());
      setStatus('ready');
    } catch {
      setStatus('error');
    }
  }

  useEffect(() => {
    if (!open) return;

    function closeFromOutside(event: Event) {
      if (event.target instanceof Node && !rootRef.current?.contains(event.target)) {
        setOpen(false);
      }
    }

    function closeOnEscape(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        event.preventDefault();
        setOpen(false);
        triggerRef.current?.focus();
      }
    }

    document.addEventListener('pointerdown', closeFromOutside);
    document.addEventListener('focusin', closeFromOutside);
    document.addEventListener('keydown', closeOnEscape);
    return () => {
      document.removeEventListener('pointerdown', closeFromOutside);
      document.removeEventListener('focusin', closeFromOutside);
      document.removeEventListener('keydown', closeOnEscape);
    };
  }, [open]);

  function toggleDropdown() {
    setOpen(!open);
    if (!open && (status === 'idle' || status === 'error')) {
      void loadCategories();
    }
  }

  return (
    <div ref={rootRef} className={mobile ? styles.mobileCategory : styles.categoryDropdown}>
      <button
        ref={triggerRef}
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        className={`${mobile ? styles.mobileNavLink : styles.navLink} ${styles.categoryTrigger}`}
        onClick={toggleDropdown}
      >
        {mobile && <FolderTree size={18} aria-hidden="true" />}
        <span>Thể loại</span>
        {!mobile && <ChevronDown size={14} className={styles.categoryChevron} aria-hidden="true" />}
      </button>

      <div id={panelId} hidden={!open} className={styles.categoryPanel}>
        <ul className={styles.categoryList}>
          <li>
            <Link href="/books" className={styles.categoryAll} onClick={() => setOpen(false)}>
              Tất cả thể loại
            </Link>
          </li>
          {categories.map((category) => (
            <li key={category.id}>
              <Link
                href={`/books?category=${encodeURIComponent(category.slug)}`}
                prefetch={false}
                onClick={() => setOpen(false)}
              >
                {category.name}
              </Link>
            </li>
          ))}
        </ul>
        {status === 'loading' && (
          <p role="status" className={styles.categoryMessage}>Đang tải thể loại…</p>
        )}
        {status === 'error' && (
          <div className={styles.categoryMessage}>
            <span role="status">Không thể tải thể loại.</span>
            <button type="button" className={styles.categoryRetry} onClick={() => void loadCategories()}>
              Thử lại
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
