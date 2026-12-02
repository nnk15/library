import { BookOpen, Flame, History, Home, Search, Users } from 'lucide-react';
import Link from 'next/link';
import { CategoryNavDropdown } from './CategoryNavDropdown';
import { HeaderAuthBar } from './HeaderAuthBar';
import { ResumeNoticeBanner } from './ResumeNoticeBanner';
import { ThemeToggle } from './ThemeToggle';
import styles from './PublicShell.module.css';

interface PublicShellProps {
  children: React.ReactNode;
}

function HeaderSearch({ mobile = false }: { mobile?: boolean }) {
  const inputId = mobile ? 'mobile-book-search' : 'header-book-search';

  return (
    <form
      action="/books"
      method="GET"
      role="search"
      className={`${styles.searchForm} ${mobile ? styles.mobileSearch : styles.desktopSearch}`}
    >
      <label htmlFor={inputId} className="sr-only">
        Tìm kiếm sách hoặc tác giả
      </label>
      <input
        id={inputId}
        name="q"
        type="search"
        placeholder="Tìm tên sách, tác giả…"
        className={styles.searchInput}
      />
      <button type="submit" aria-label="Tìm kiếm" className={styles.searchSubmit}>
        <Search size={16} aria-hidden="true" />
      </button>
    </form>
  );
}

export function PublicShell({ children }: PublicShellProps) {
  return (
    <div className={styles.wrapper}>
      <header className={styles.header}>
        <div className={`container ${styles.headerInner}`}>
          <div className={styles.leftGroup}>
            <Link href="/" className={styles.brand}>
              LIBRARY
            </Link>

            <nav aria-label="Điều hướng chính" className={styles.desktopNav}>
              <Link href="/" className={styles.navLink}>
                Trang chủ
              </Link>
              <Link href="/books" className={styles.navLink}>
                Kho sách
              </Link>
              <CategoryNavDropdown />
              <Link href="/authors" className={styles.navLink}>
                Tác giả
              </Link>
              <Link href="/books?sort=featured" className={styles.navLink}>
                Nổi bật
              </Link>
              <Link href="/account/history" className={styles.navLink}>
                Lịch sử
              </Link>
            </nav>
          </div>

          <HeaderSearch />

          <div className={styles.rightGroup}>
            <HeaderAuthBar />
            <ThemeToggle />
          </div>

          <nav aria-label="Điều hướng di động" className={styles.mobileNav}>
            <Link href="/" className={styles.mobileNavLink} aria-label="Trang chủ">
              <Home size={18} aria-hidden="true" />
            </Link>
            <Link href="/books" className={styles.mobileNavLink} aria-label="Kho sách">
              <BookOpen size={18} aria-hidden="true" />
            </Link>
            <CategoryNavDropdown mobile />
            <Link href="/authors" className={styles.mobileNavLink} aria-label="Tác giả">
              <Users size={18} aria-hidden="true" />
            </Link>
            <Link href="/books?sort=featured" className={styles.mobileNavLink} aria-label="Nổi bật">
              <Flame size={18} aria-hidden="true" />
            </Link>
            <Link href="/account/history" className={styles.mobileNavLink} aria-label="Lịch sử">
              <History size={18} aria-hidden="true" />
            </Link>
          </nav>

          <HeaderSearch mobile />
        </div>
      </header>

      <main className={`container ${styles.main}`}>
        <ResumeNoticeBanner />
        {children}
      </main>

      <footer className={styles.footer}>
        <div className="container">
          <div className={styles.footerGrid}>
            <div>
              <div className={styles.brand} style={{ marginBottom: '8px' }}>
                LIBRARY
              </div>
              <p style={{ color: 'var(--color-muted)', fontSize: 'var(--text-small)', margin: 0, maxWidth: '380px' }}>
                Thư viện đọc sách trực tuyến phi thương mại phục vụ học tập &amp; Portfolio. Đọc miễn phí 100% chương đã
                công bố, không quảng cáo, không thu phí.
              </p>
            </div>
            <div>
              <div className={styles.footerTitle}>Khám phá</div>
              <ul className={styles.footerLinks}>
                <li>
                  <Link href="/">Trang chủ</Link>
                </li>
                <li>
                  <Link href="/books">Kho sách</Link>
                </li>
                <li>
                  <Link href="/authors">Tác giả</Link>
                </li>
                <li>
                  <Link href="/books?sort=featured">Sách nổi bật</Link>
                </li>
              </ul>
            </div>
            <div>
              <div className={styles.footerTitle}>Thông tin dự án</div>
              <ul className={styles.footerLinks}>
                <li>
                  <Link href="/about">Giới thiệu</Link>
                </li>
                <li>
                  <Link href="/terms">Điều khoản sử dụng</Link>
                </li>
                <li>
                  <Link href="/privacy">Quyền riêng tư</Link>
                </li>
                <li>
                  <Link href="/credits">Nguồn nội dung &amp; Giấy phép</Link>
                </li>
              </ul>
            </div>
          </div>

          <div className={styles.footerNote}>
            Library MVP — Dự án học tập phi thương mại. Toàn bộ tác phẩm mẫu được biên soạn hợp pháp hoặc từ miền công
            cộng.
          </div>
        </div>
      </footer>
    </div>
  );
}
