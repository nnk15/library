'use client';

import {
  AlertCircle,
  BookOpen,
  FolderTree,
  KeyRound,
  LayoutDashboard,
  LogOut,
  MessageSquare,
  RotateCcw,
  ShieldCheck,
  User,
  Users,
} from 'lucide-react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { ApiClientError, apiFetch } from '@/lib/api-client';
import { formatLogoutError, logoutUser, type UserDto } from '@/lib/auth-client';
import { ThemeToggle } from './ThemeToggle';
import styles from './AdminShell.module.css';

type AdminAuthState =
  | { kind: 'loading' }
  | { kind: 'ready'; user: UserDto }
  | { kind: 'forbidden'; message: string }
  | { kind: 'error'; message: string };

interface AdminShellProps {
  children: (user: UserDto) => React.ReactNode;
}

const ADMIN_NAV_ITEMS = [
  { href: '/admin', label: 'Tổng quan', icon: LayoutDashboard, exact: true },
  { href: '/admin/books', label: 'Sách', icon: BookOpen, exact: false },
  { href: '/admin/categories', label: 'Thể loại', icon: FolderTree, exact: false },
  { href: '/admin/users', label: 'Độc giả', icon: Users, exact: false },
  { href: '/admin/feedback', label: 'Bình luận', icon: MessageSquare, exact: false },
  { href: '/admin/profile', label: 'Hồ sơ', icon: User, exact: false },
  { href: '/admin/password', label: 'Đổi mật khẩu', icon: KeyRound, exact: false },
] as const;

export function AdminShell({ children }: AdminShellProps) {
  const router = useRouter();
  const pathname = usePathname() || '/admin';
  const [state, setState] = useState<AdminAuthState>({ kind: 'loading' });
  const [loggingOut, setLoggingOut] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    apiFetch<UserDto>('/api/v1/admin/profile', { method: 'GET' })
      .then((res) => {
        if (!active) return;
        setState({ kind: 'ready', user: res.data });
      })
      .catch((err) => {
        if (!active) return;
        if (err instanceof ApiClientError) {
          if (err.status === 401) {
            router.replace(`/admin/login?next=${encodeURIComponent(pathname)}`);
            return;
          }
          if (err.status === 403) {
            setState({ kind: 'forbidden', message: err.message });
            return;
          }
          setState({ kind: 'error', message: err.message });
          return;
        }
        setState({ kind: 'error', message: 'Không thể kết nối tới máy chủ. Vui lòng thử lại.' });
      });
    return () => {
      active = false;
    };
  }, [pathname, router]);

  async function handleLogout() {
    setLoggingOut(true);
    setLogoutError(null);
    try {
      await logoutUser();
      router.replace('/admin/login');
    } catch (err) {
      // UF-06: Inform Admin to retry instead of faking success
      setLogoutError(formatLogoutError(err));
      setLoggingOut(false);
    }
  }

  return (
    <div className={`container ${styles.shell}`}>
      <header className={styles.header}>
        <div className={styles.brandGroup}>
          <Link href="/" className={styles.brand}>
            LIBRARY
          </Link>
          <span className={styles.adminBadge}>
            <ShieldCheck size={14} aria-hidden="true" />
            <span>Quản trị</span>
          </span>
        </div>

        <div className={styles.headerActions}>
          <ThemeToggle />
          {state.kind === 'ready' && (
            <button
              type="button"
              onClick={handleLogout}
              disabled={loggingOut}
              className={styles.btnSecondary}
            >
              <LogOut size={16} aria-hidden="true" />
              <span>{loggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}</span>
            </button>
          )}
        </div>
      </header>

      {logoutError && (
        <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
            <AlertCircle size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
            <span>{logoutError}</span>
          </span>
          <button
            type="button"
            onClick={handleLogout}
            disabled={loggingOut}
            className={styles.btnDangerOutline}
          >
            <RotateCcw size={14} aria-hidden="true" />
            <span>Thử lại</span>
          </button>
        </div>
      )}

      {state.kind === 'loading' && (
        <p role="status" className={styles.pageSubtitle}>
          Đang xác thực quyền quản trị…
        </p>
      )}

      {state.kind === 'forbidden' && (
        <section role="alert" className={`${styles.alert} ${styles.alertError}`} style={{ flexDirection: 'column', alignItems: 'flex-start' }}>
          <h1 style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: 'var(--text-h2)', margin: 0 }}>
            <AlertCircle size={22} aria-hidden="true" />
            <span>403 — Không có quyền truy cập</span>
          </h1>
          <p style={{ margin: 0 }}>{state.message}</p>
          <Link href="/" style={{ fontWeight: 600 }}>
            ← Quay về Trang chủ
          </Link>
        </section>
      )}

      {state.kind === 'error' && (
        <section role="alert" className={`${styles.alert} ${styles.alertError}`}>
          <span>{state.message}</span>
        </section>
      )}

      {state.kind === 'ready' && (
        <>
          <nav aria-label="Điều hướng quản trị" className={styles.nav}>
            {ADMIN_NAV_ITEMS.map((item) => {
              const Icon = item.icon;
              const isActive = item.exact
                ? pathname === item.href
                : pathname === item.href || pathname.startsWith(`${item.href}/`);
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={isActive ? 'page' : undefined}
                  className={`${styles.navLink} ${isActive ? styles.navLinkActive : ''}`}
                >
                  <Icon size={16} aria-hidden="true" />
                  <span>{item.label}</span>
                </Link>
              );
            })}
          </nav>

          <main>{children(state.user)}</main>
        </>
      )}
    </div>
  );
}
