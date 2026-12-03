'use client';

import { Flame, Home, Users } from 'lucide-react';
import Link from 'next/link';
import { usePathname, useSearchParams } from 'next/navigation';
import { Suspense } from 'react';
import { CategoryNavDropdown } from './CategoryNavDropdown';
import styles from './PublicShell.module.css';

interface HeaderCenterNavProps {
  mobile?: boolean;
}

function CenterNavItems({ mobile = false }: HeaderCenterNavProps) {
  const pathname = usePathname() || '/';
  const searchParams = useSearchParams();
  const sort = (searchParams.get('sort') ?? '').toLowerCase();
  const category = (searchParams.get('category') ?? '').trim();

  const isHome = pathname === '/';
  const isFeatured = pathname === '/books' && sort === 'featured';
  const isAuthors = pathname === '/authors' || pathname.startsWith('/authors/');
  const isCategory = pathname === '/books' && Boolean(category);

  if (mobile) {
    return (
      <nav aria-label="Điều hướng chính di động" className={styles.mobileNav}>
        <Link
          href="/"
          aria-current={isHome ? 'page' : undefined}
          className={`${styles.mobileNavLink} ${isHome ? styles.mobileNavLinkActive : ''}`}
        >
          <Home size={16} aria-hidden="true" />
          <span>Trang chủ</span>
        </Link>
        <Link
          href="/books?sort=featured"
          aria-current={isFeatured ? 'page' : undefined}
          className={`${styles.mobileNavLink} ${isFeatured ? styles.mobileNavLinkActive : ''}`}
        >
          <Flame size={16} aria-hidden="true" />
          <span>Nổi bật</span>
        </Link>
        <Link
          href="/authors"
          aria-current={isAuthors ? 'page' : undefined}
          className={`${styles.mobileNavLink} ${isAuthors ? styles.mobileNavLinkActive : ''}`}
        >
          <Users size={16} aria-hidden="true" />
          <span>Tác giả</span>
        </Link>
        <CategoryNavDropdown mobile active={isCategory} />
      </nav>
    );
  }

  return (
    <nav aria-label="Điều hướng chính" className={styles.centerNav}>
      <Link
        href="/"
        aria-current={isHome ? 'page' : undefined}
        className={`${styles.navLink} ${isHome ? styles.navLinkActive : ''}`}
      >
        Trang chủ
      </Link>
      <Link
        href="/books?sort=featured"
        aria-current={isFeatured ? 'page' : undefined}
        className={`${styles.navLink} ${isFeatured ? styles.navLinkActive : ''}`}
      >
        Nổi bật
      </Link>
      <Link
        href="/authors"
        aria-current={isAuthors ? 'page' : undefined}
        className={`${styles.navLink} ${isAuthors ? styles.navLinkActive : ''}`}
      >
        Tác giả
      </Link>
      <CategoryNavDropdown active={isCategory} />
    </nav>
  );
}

function CenterNavFallback({ mobile = false }: HeaderCenterNavProps) {
  if (mobile) {
    return (
      <nav aria-label="Điều hướng chính di động" className={styles.mobileNav}>
        <Link href="/" className={styles.mobileNavLink}>
          <Home size={16} aria-hidden="true" />
          <span>Trang chủ</span>
        </Link>
        <Link href="/books?sort=featured" className={styles.mobileNavLink}>
          <Flame size={16} aria-hidden="true" />
          <span>Nổi bật</span>
        </Link>
        <Link href="/authors" className={styles.mobileNavLink}>
          <Users size={16} aria-hidden="true" />
          <span>Tác giả</span>
        </Link>
        <CategoryNavDropdown mobile />
      </nav>
    );
  }

  return (
    <nav aria-label="Điều hướng chính" className={styles.centerNav}>
      <Link href="/" className={styles.navLink}>
        Trang chủ
      </Link>
      <Link href="/books?sort=featured" className={styles.navLink}>
        Nổi bật
      </Link>
      <Link href="/authors" className={styles.navLink}>
        Tác giả
      </Link>
      <CategoryNavDropdown />
    </nav>
  );
}

export function HeaderCenterNav({ mobile = false }: HeaderCenterNavProps) {
  return (
    <Suspense fallback={<CenterNavFallback mobile={mobile} />}>
      <CenterNavItems mobile={mobile} />
    </Suspense>
  );
}
