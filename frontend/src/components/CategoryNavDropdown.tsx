'use client';

import { ChevronDown, FolderTree } from 'lucide-react';
import Link from 'next/link';
import { useId, useState } from 'react';
import { listPublicCategories, type PublicCategoryDto } from '@/lib/category-client';
import styles from './PublicShell.module.css';
import { useHeaderDisclosure } from './useHeaderDisclosure';

interface CategoryNavDropdownProps {
  mobile?: boolean;
  active?: boolean;
}

export function CategoryNavDropdown({ mobile = false, active = false }: CategoryNavDropdownProps) {
  const panelId = useId();
  const { open, setOpen, rootRef, triggerRef } = useHeaderDisclosure();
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

  function toggleDropdown() {
    setOpen(!open);
    if (!open && (status === 'idle' || status === 'error')) {
      void loadCategories();
    }
  }

  const triggerClassName = mobile
    ? `${styles.mobileNavLink} ${styles.categoryTrigger} ${active ? styles.mobileNavLinkActive : ''}`
    : `${styles.navLink} ${styles.categoryTrigger} ${active ? styles.navLinkActive : ''}`;

  return (
    <div ref={rootRef} className={mobile ? styles.mobileCategory : styles.categoryDropdown}>
      <button
        ref={triggerRef}
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        className={triggerClassName}
        onClick={toggleDropdown}
      >
        {mobile && <FolderTree size={16} aria-hidden="true" />}
        <span>Thể loại</span>
        <ChevronDown size={14} className={styles.categoryChevron} aria-hidden="true" />
      </button>

      <div id={panelId} hidden={!open} className={styles.headerPopover}>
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
                <span>{category.name}</span>
                <span className={styles.categoryCount}>{category.publishedBookCount}</span>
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
