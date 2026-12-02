import { BookOpen, Clock, FolderTree, Home, Search, Star } from 'lucide-react';
import Link from 'next/link';
import { HeaderAuthBar } from './HeaderAuthBar';
import { ResumeNoticeBanner } from './ResumeNoticeBanner';
import { ThemeToggle } from './ThemeToggle';
import styles from './PublicShell.module.css';

interface PublicShellProps {
  children: React.ReactNode;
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
              <Link href="/books?sort=featured" className={styles.navLink}>
                Nổi bật
              </Link>
              <Link href="/about" className={styles.navLink}>
                Giới thiệu
              </Link>
            </nav>
          </div>

          <form action="/books" method="GET" role="search" className={styles.searchForm}>
            <label htmlFor="header-book-search" className="sr-only">
              Tìm kiếm sách hoặc tác giả
            </label>
            <input
              id="header-book-search"
              name="q"
              type="search"
              placeholder="Tìm tên sách, tác giả…"
              className={styles.searchInput}
            />
            <button
              type="submit"
              aria-label="Tìm kiếm"
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
                minWidth: '40px',
                minHeight: '40px',
                borderRadius: 'var(--radius-pill)',
                border: '1px solid var(--color-border)',
                background: 'var(--color-surface-alt)',
                color: 'var(--color-text)',
                cursor: 'pointer',
              }}
            >
              <Search size={16} aria-hidden="true" />
            </button>
          </form>

          <div className={styles.rightGroup}>
            <HeaderAuthBar />
            <ThemeToggle />
          </div>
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

      <nav aria-label="Điều hướng di động" className={styles.mobileNav}>
        <Link href="/" className={styles.mobileNavLink}>
          <Home size={18} aria-hidden="true" />
          <span>Trang chủ</span>
        </Link>
        <Link href="/books" className={styles.mobileNavLink}>
          <BookOpen size={18} aria-hidden="true" />
          <span>Kho sách</span>
        </Link>
        <Link href="/#categories" className={styles.mobileNavLink}>
          <FolderTree size={18} aria-hidden="true" />
          <span>Thể loại</span>
        </Link>
        <Link href="/books?sort=featured" className={styles.mobileNavLink}>
          <Star size={18} aria-hidden="true" />
          <span>Nổi bật</span>
        </Link>
        <Link href="/account/history" className={styles.mobileNavLink}>
          <Clock size={18} aria-hidden="true" />
          <span>Lịch sử</span>
        </Link>
      </nav>
    </div>
  );
}
