'use client';

import { AlertCircle, LogOut, RotateCcw, ShieldCheck } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { ApiClientError, apiFetch } from '@/lib/api-client';
import { formatLogoutError, logoutUser, type UserDto } from '@/lib/auth-client';
import { ThemeToggle } from './ThemeToggle';

type AdminState =
  | { kind: 'loading' }
  | { kind: 'ready'; user: UserDto }
  | { kind: 'forbidden'; message: string }
  | { kind: 'error'; message: string };

export function AdminHomeClient() {
  const router = useRouter();
  const [state, setState] = useState<AdminState>({ kind: 'loading' });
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
            router.replace('/admin/login?next=/admin');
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
  }, [router]);

  async function handleLogout() {
    setLoggingOut(true);
    setLogoutError(null);
    try {
      await logoutUser();
      router.replace('/admin/login');
    } catch (err) {
      // UF-06: Inform Admin to retry instead of silently failing or faking logout
      setLogoutError(formatLogoutError(err));
      setLoggingOut(false);
    }
  }

  return (
    <main className="container" style={{ paddingBlock: 'var(--space-6)' }}>
      <header
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 'var(--space-4)',
          flexWrap: 'wrap',
          paddingBottom: 'var(--space-4)',
          marginBottom: 'var(--space-6)',
          borderBottom: '1px solid var(--color-border-subtle)',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)' }}>
          <Link
            href="/"
            style={{
              fontFamily: 'var(--font-lora), var(--font-reading)',
              fontSize: '22px',
              fontWeight: 700,
              letterSpacing: '0.06em',
            }}
          >
            LIBRARY
          </Link>
          <span
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              fontSize: 'var(--text-meta)',
              fontWeight: 600,
              color: 'var(--color-info)',
              background: 'var(--color-info-bg)',
              padding: '4px 10px',
              borderRadius: 'var(--radius-pill)',
            }}
          >
            <ShieldCheck size={14} aria-hidden="true" />
            <span>Quản trị</span>
          </span>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)' }}>
          <ThemeToggle />
          {state.kind === 'ready' && (
            <button
              type="button"
              onClick={handleLogout}
              disabled={loggingOut}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '6px',
                minHeight: 'var(--touch-target)',
                padding: '8px 14px',
                borderRadius: 'var(--radius-md)',
                border: '1px solid var(--color-border)',
                background: 'var(--color-surface)',
                color: 'var(--color-text)',
                fontWeight: 500,
                cursor: 'pointer',
              }}
            >
              <LogOut size={16} aria-hidden="true" />
              <span>{loggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}</span>
            </button>
          )}
        </div>
      </header>

      {logoutError && (
        <div
          role="alert"
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 'var(--space-3)',
            padding: 'var(--space-3) var(--space-4)',
            marginBottom: 'var(--space-4)',
            borderRadius: 'var(--radius-md)',
            background: 'var(--color-danger-bg)',
            color: 'var(--color-danger)',
            border: '1px solid var(--color-danger)',
            fontSize: 'var(--text-small)',
          }}
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
            <AlertCircle size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
            <span>{logoutError}</span>
          </span>
          <button
            type="button"
            onClick={handleLogout}
            disabled={loggingOut}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              minHeight: '36px',
              padding: '6px 12px',
              borderRadius: 'var(--radius-sm)',
              border: '1px solid var(--color-danger)',
              background: 'var(--color-surface)',
              color: 'var(--color-danger)',
              fontWeight: 600,
              cursor: 'pointer',
            }}
          >
            <RotateCcw size={14} aria-hidden="true" />
            <span>Thử lại</span>
          </button>
        </div>
      )}

      {state.kind === 'loading' && (
        <p role="status" style={{ color: 'var(--color-muted)' }}>
          Đang xác thực quyền quản trị…
        </p>
      )}

      {state.kind === 'forbidden' && (
        <section
          role="alert"
          style={{
            background: 'var(--color-danger-bg)',
            color: 'var(--color-danger)',
            border: '1px solid var(--color-danger)',
            borderRadius: 'var(--radius-lg)',
            padding: 'var(--space-5)',
          }}
        >
          <h1 style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: 'var(--text-h2)' }}>
            <AlertCircle size={22} aria-hidden="true" />
            <span>403 — Không có quyền truy cập</span>
          </h1>
          <p>{state.message}</p>
          <Link href="/" style={{ fontWeight: 600 }}>
            ← Quay về Trang chủ
          </Link>
        </section>
      )}

      {state.kind === 'error' && (
        <section role="alert" style={{ color: 'var(--color-danger)' }}>
          <p>{state.message}</p>
        </section>
      )}

      {state.kind === 'ready' && (
        <section
          style={{
            background: 'var(--color-surface)',
            border: '1px solid var(--color-border-subtle)',
            borderLeft: '4px solid var(--color-primary)',
            borderRadius: 'var(--radius-lg)',
            padding: 'var(--space-6)',
            boxShadow: 'var(--shadow-sm)',
          }}
        >
          <h1>Xin chào, {state.user.displayName}</h1>
          <p style={{ color: 'var(--color-muted)', marginBottom: 'var(--space-4)' }}>
            Phiên quản trị đã được xác thực ({state.user.email}). Các mô-đun quản lý Thể loại, Sách, Chương và Độc giả sẽ được tích hợp lần lượt từ Slice 03 đến Slice 09.
          </p>
          <Link href="/" style={{ fontWeight: 600 }}>
            Xem giao diện thư viện công khai →
          </Link>
        </section>
      )}
    </main>
  );
}
