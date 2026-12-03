import { Search } from 'lucide-react';
import Link from 'next/link';
import { HeaderAuthBar } from './HeaderAuthBar';
import { HeaderCenterNav } from './HeaderCenterNav';
import { MobilePersonalBar, PublicSidebar } from './PublicSidebar';
import { ResumeNoticeBanner } from './ResumeNoticeBanner';
import { ThemeToggle } from './ThemeToggle';
import styles from './PublicShell.module.css';

interface PublicShellProps {
  children: React.ReactNode;
  showSidebar?: boolean;
  rightSidebar?: React.ReactNode;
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
        placeholder={mobile ? 'Tìm tên sách, tác giả…' : 'Tìm kiếm…'}
        className={styles.searchInput}
      />
      <button type="submit" aria-label="Tìm kiếm" className={styles.searchSubmit}>
        <Search size={14} aria-hidden="true" />
      </button>
    </form>
  );
}

export function PublicShell({
  children,
  showSidebar = true,
  rightSidebar,
}: PublicShellProps) {
  const hasRightSidebar = Boolean(rightSidebar);

  return (
    <div className={styles.wrapper}>
      <header className={styles.header}>
        <div className={styles.headerInner}>
          {/* Sát trái: LIBRARY + Thanh tìm kiếm */}
          <div className={styles.leftZone}>
            <Link href="/" className={styles.brand}>
              <span className={styles.brandMark} aria-hidden="true" />
              <span>LIBRARY</span>
            </Link>
            <HeaderSearch />
          </div>

          {/* Giữa: Trang chủ + Nổi bật + Tác giả + Thể loại */}
          <div className={styles.centerZone}>
            <HeaderCenterNav />
          </div>

          {/* Bên phải: Đăng nhập + Đăng ký (+ Thông báo khi đã đăng nhập) + ThemeToggle */}
          <div className={styles.rightZone}>
            <HeaderAuthBar />
            <ThemeToggle compact />
          </div>

          {/* Responsive search & nav for mobile / small tablet */}
          <HeaderSearch mobile />
          <HeaderCenterNav mobile />
        </div>
      </header>

      <div
        className={`${styles.shellBody} ${showSidebar ? styles.shellBodyWithSidebar : ''} ${
          hasRightSidebar ? styles.shellBodyWithRightSidebar : ''
        }`}
      >
        {showSidebar && (
          <>
            <PublicSidebar />
            <MobilePersonalBar />
          </>
        )}

        <main
          className={
            showSidebar
              ? `${styles.mainWithSidebar} ${hasRightSidebar ? styles.mainWithRightSidebar : ''}`
              : `container ${styles.main}`
          }
        >
          <div className={showSidebar ? styles.mainInner : undefined}>
            <ResumeNoticeBanner />
            {children}
          </div>
        </main>

        {rightSidebar && (
          <aside className={styles.rightSidebar} aria-label="Bảng xếp hạng sách">
            <div className={styles.rightSidebarSticky}>{rightSidebar}</div>
          </aside>
        )}
      </div>

      <footer className={styles.footer}>
        <div className={styles.footerInner}>
          <div className={styles.footerGrid}>
            <div>
              <div className={styles.footerBrand}>
                <span className={styles.brandMark} aria-hidden="true" />
                <span>LIBRARY</span>
              </div>
              <p className={styles.footerLead}>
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
                  <Link href="/books?sort=featured">Sách nổi bật</Link>
                </li>
                <li>
                  <Link href="/authors">Tác giả</Link>
                </li>
                <li>
                  <Link href="/books">Kho sách</Link>
                </li>
              </ul>
            </div>
            <div>
              <div className={styles.footerTitle}>Không gian cá nhân</div>
              <ul className={styles.footerLinks}>
                <li>
                  <Link href="/account/history">Lịch sử đọc</Link>
                </li>
                <li>
                  <Link href="/account/bookshelf">Thư viện của bạn</Link>
                </li>
                <li>
                  <Link href="/account/profile">Hồ sơ cá nhân</Link>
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
