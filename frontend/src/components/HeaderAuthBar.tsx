'use client';

import { AlertCircle, Bookmark, Clock, LogIn, LogOut, RotateCcw, ShieldCheck, User, UserPlus } from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useState } from 'react';
import {
  formatLogoutError,
  getSessionState,
  logoutUser,
  type SessionStatus,
  type UserDto,
} from '@/lib/auth-client';

export function HeaderAuthBar() {
  const router = useRouter();
  const [status, setStatus] = useState<SessionStatus | 'loading'>('loading');
  const [user, setUser] = useState<UserDto | null>(null);
  const [lockedNotice, setLockedNotice] = useState<string | null>(null);
  const [sessionError, setSessionError] = useState<string | null>(null);
  const [logoutError, setLogoutError] = useState<string | null>(null);
  const [loggingOut, setLoggingOut] = useState(false);

  const checkSession = useCallback(async () => {
    setStatus('loading');
    setSessionError(null);
    const state = await getSessionState();
    setStatus(state.status);
    setUser(state.user);
    setLockedNotice(state.lockedNotice);
    setSessionError(state.errorMessage);
  }, []);

  useEffect(() => {
    let active = true;
    getSessionState().then((state) => {
      if (!active) return;
      setStatus(state.status);
      setUser(state.user);
      setLockedNotice(state.lockedNotice);
      setSessionError(state.errorMessage);
    });
    return () => {
      active = false;
    };
  }, []);

  async function handleLogout() {
    setLoggingOut(true);
    setLogoutError(null);
    try {
      await logoutUser();
      setUser(null);
      setStatus('guest');
      router.refresh();
    } catch (err) {
      // UF-06: Keep current session state and inform user to retry instead of faking success
      setLogoutError(formatLogoutError(err));
    } finally {
      setLoggingOut(false);
    }
  }

  const buttonStyle: React.CSSProperties = {
    display: 'inline-flex',
    alignItems: 'center',
    gap: '6px',
    minHeight: 'var(--touch-target)',
    padding: '8px 14px',
    borderRadius: 'var(--radius-md)',
    border: '1px solid var(--color-border)',
    background: 'var(--color-surface)',
    color: 'var(--color-text)',
    fontSize: 'var(--text-button)',
    fontWeight: 500,
    cursor: 'pointer',
    textDecoration: 'none',
  };

  const primaryLinkStyle: React.CSSProperties = {
    ...buttonStyle,
    border: '1px solid var(--color-primary)',
    background: 'var(--color-primary)',
    color: 'var(--color-on-primary)',
    fontWeight: 600,
  };

  const alertMessage = logoutError ?? lockedNotice ?? sessionError;

  return (
    <>
      <nav aria-label="Tài khoản" style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)', flexWrap: 'wrap' }}>
        {status === 'loading' ? null : status === 'authenticated' && user ? (
          <>
            <span
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '6px',
                padding: '6px 12px',
                borderRadius: 'var(--radius-pill)',
                background: 'var(--color-surface-alt)',
                color: 'var(--color-text)',
                fontSize: 'var(--text-small)',
                fontWeight: 500,
              }}
            >
              {user.role === 'admin' ? (
                <ShieldCheck size={16} aria-hidden="true" />
              ) : (
                <User size={16} aria-hidden="true" />
              )}
              <span>{user.displayName}</span>
            </span>

            {user.role === 'reader' && (
              <>
                <Link href="/account/bookshelf" style={buttonStyle}>
                  <Bookmark size={16} aria-hidden="true" />
                  <span>Tủ sách</span>
                </Link>
                <Link href="/account/history" style={buttonStyle}>
                  <Clock size={16} aria-hidden="true" />
                  <span>Lịch sử</span>
                </Link>
                <Link href="/account/profile" style={buttonStyle}>
                  <User size={16} aria-hidden="true" />
                  <span>Hồ sơ</span>
                </Link>
              </>
            )}

            {user.role === 'admin' && (
              <Link href="/admin" style={primaryLinkStyle}>
                <ShieldCheck size={16} aria-hidden="true" />
                <span>Trang quản trị</span>
              </Link>
            )}

            <button
              type="button"
              onClick={handleLogout}
              disabled={loggingOut}
              style={buttonStyle}
            >
              <LogOut size={16} aria-hidden="true" />
              <span>{loggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}</span>
            </button>
          </>
        ) : status === 'unavailable' ? (
          <button
            type="button"
            onClick={() => void checkSession()}
            style={buttonStyle}
          >
            <RotateCcw size={16} aria-hidden="true" />
            <span>Thử kết nối lại</span>
          </button>
        ) : (
          <>
            <Link href="/login" style={buttonStyle}>
              <LogIn size={16} aria-hidden="true" />
              <span>Đăng nhập</span>
            </Link>
            <Link href="/register" style={primaryLinkStyle}>
              <UserPlus size={16} aria-hidden="true" />
              <span>Đăng ký</span>
            </Link>
          </>
        )}
      </nav>

      {alertMessage && (
        <div
          role="alert"
          style={{
            width: '100%',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: '8px',
            padding: '10px 14px',
            borderRadius: 'var(--radius-md)',
            background: 'var(--color-danger-bg)',
            color: 'var(--color-danger)',
            border: '1px solid var(--color-danger)',
            fontSize: 'var(--text-small)',
            marginTop: 'var(--space-2)',
          }}
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
            <AlertCircle size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
            <span>{alertMessage}</span>
          </span>
          {logoutError && user ? (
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
          ) : status === 'unavailable' ? (
            <button
              type="button"
              onClick={() => void checkSession()}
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
          ) : null}
        </div>
      )}
    </>
  );
}
