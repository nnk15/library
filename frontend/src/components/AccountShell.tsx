'use client';

import { AlertCircle, BarChart3, Bookmark, Clock, KeyRound, Notebook, User } from 'lucide-react';
import Link from 'next/link';
import { usePathname, useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { ApiClientError, apiFetch } from '@/lib/api-client';
import type { UserDto } from '@/lib/auth-client';
import { PublicShell } from './PublicShell';
import styles from './AdminShell.module.css';

type ReaderAuthState =
  | { kind: 'loading' }
  | { kind: 'ready'; user: UserDto }
  | { kind: 'forbidden'; message: string }
  | { kind: 'error'; message: string };

interface AccountShellProps {
  children: (user: UserDto, setUser: (u: UserDto) => void) => React.ReactNode;
}

const ACCOUNT_NAV = [
  { href: '/account/profile', label: 'Hồ sơ cá nhân', icon: User },
  { href: '/account/bookshelf', label: 'Tủ sách', icon: Bookmark },
  { href: '/account/history', label: 'Lịch sử đọc', icon: Clock },
  { href: '/account/notes', label: 'Ghi chú', icon: Notebook },
  { href: '/account/insights', label: 'Thống kê đọc', icon: BarChart3 },
  { href: '/account/password', label: 'Đổi mật khẩu', icon: KeyRound },
] as const;

export function AccountShell({ children }: AccountShellProps) {
  const router = useRouter();
  const pathname = usePathname() || '/account/profile';
  const [state, setState] = useState<ReaderAuthState>({ kind: 'loading' });

  useEffect(() => {
    let active = true;
    apiFetch<UserDto>('/api/v1/account/profile', { method: 'GET' })
      .then((res) => {
        if (!active) return;
        setState({ kind: 'ready', user: res.data });
      })
      .catch((err) => {
        if (!active) return;
        if (err instanceof ApiClientError) {
          if (err.status === 401) {
            router.replace(`/login?next=${encodeURIComponent(pathname)}`);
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

  return (
    <PublicShell>
      {state.kind === 'loading' && (
        <p role="status" className={styles.pageSubtitle}>
          Đang tải thông tin tài khoản độc giả…
        </p>
      )}

      {state.kind === 'forbidden' && (
        <section role="alert" className={`${styles.alert} ${styles.alertError}`} style={{ flexDirection: 'column', alignItems: 'flex-start' }}>
          <h1 style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: 'var(--text-h2)', margin: 0 }}>
            <AlertCircle size={22} aria-hidden="true" />
            <span>403 — Khu vực chỉ dành cho Độc giả</span>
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
          <nav aria-label="Điều hướng tài khoản độc giả" className={styles.nav}>
            {ACCOUNT_NAV.map((item) => {
              const Icon = item.icon;
              const active = pathname === item.href;
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={active ? 'page' : undefined}
                  className={`${styles.navLink} ${active ? styles.navLinkActive : ''}`}
                >
                  <Icon size={16} aria-hidden="true" />
                  <span>{item.label}</span>
                </Link>
              );
            })}
          </nav>

          {children(state.user, (updated) => setState({ kind: 'ready', user: updated }))}
        </>
      )}
    </PublicShell>
  );
}
