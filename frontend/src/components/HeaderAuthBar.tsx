'use client';

import {
  AlertCircle,
  BookMarked,
  ChevronDown,
  History,
  KeyRound,
  LogIn,
  LogOut,
  RotateCcw,
  ShieldCheck,
  User,
  UserPlus,
} from 'lucide-react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useCallback, useEffect, useId, useState } from 'react';
import {
  formatLogoutError,
  getSessionState,
  logoutUser,
  type SessionStatus,
  type UserDto,
} from '@/lib/auth-client';
import { NotificationDropdown } from './NotificationDropdown';
import styles from './PublicShell.module.css';
import { useHeaderDisclosure } from './useHeaderDisclosure';

export function HeaderAuthBar() {
  const router = useRouter();
  const menuId = useId();
  const { open, setOpen, rootRef, triggerRef } = useHeaderDisclosure();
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
      setOpen(false);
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

  const alertMessage = logoutError ?? lockedNotice ?? sessionError;

  return (
    <>
      <div className={styles.authGroup}>
        {status === 'loading' ? (
          <div className={styles.authSkeleton} aria-hidden="true" />
        ) : status === 'authenticated' && user ? (
          <>
            <div ref={rootRef} className={styles.accountMenuWrap}>
              <button
                ref={triggerRef}
                type="button"
                aria-expanded={open}
                aria-controls={menuId}
                onClick={() => setOpen(!open)}
                className={styles.accountTrigger}
              >
                <span className={styles.accountAvatar} aria-hidden="true">
                  {user.role === 'admin' ? <ShieldCheck size={13} /> : <User size={13} />}
                </span>
                <span className={styles.accountName}>{user.displayName}</span>
                <ChevronDown size={13} className={styles.categoryChevron} aria-hidden="true" />
              </button>

              <div
                id={menuId}
                hidden={!open}
                className={`${styles.headerPopover} ${styles.accountPopover}`}
              >
                <div className={styles.accountPopoverHeader}>
                  <span className={styles.accountPopoverName}>{user.displayName}</span>
                  <span className={styles.accountPopoverRole}>
                    {user.role === 'admin' ? 'Quản trị viên' : 'Độc giả'}
                  </span>
                </div>

                <ul className={styles.accountPopoverList}>
                  {user.role === 'reader' && (
                    <>
                      <li>
                        <Link href="/account/bookshelf" onClick={() => setOpen(false)}>
                          <BookMarked size={15} aria-hidden="true" />
                          <span>Thư viện của bạn</span>
                        </Link>
                      </li>
                      <li>
                        <Link href="/account/history" onClick={() => setOpen(false)}>
                          <History size={15} aria-hidden="true" />
                          <span>Lịch sử đọc</span>
                        </Link>
                      </li>
                      <li>
                        <Link href="/account/profile" onClick={() => setOpen(false)}>
                          <User size={15} aria-hidden="true" />
                          <span>Hồ sơ cá nhân</span>
                        </Link>
                      </li>
                      <li>
                        <Link href="/account/password" onClick={() => setOpen(false)}>
                          <KeyRound size={15} aria-hidden="true" />
                          <span>Đổi mật khẩu</span>
                        </Link>
                      </li>
                    </>
                  )}

                  {user.role === 'admin' && (
                    <li>
                      <Link href="/admin" className={styles.accountAdminLink} onClick={() => setOpen(false)}>
                        <ShieldCheck size={15} aria-hidden="true" />
                        <span>Trang quản trị</span>
                      </Link>
                    </li>
                  )}

                  <li className={styles.accountPopoverDivider} aria-hidden="true" />

                  <li>
                    <button
                      type="button"
                      onClick={handleLogout}
                      disabled={loggingOut}
                      className={styles.accountLogoutBtn}
                    >
                      <LogOut size={15} aria-hidden="true" />
                      <span>{loggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}</span>
                    </button>
                  </li>
                </ul>
              </div>
            </div>
            <NotificationDropdown />
          </>
        ) : status === 'unavailable' ? (
          <button
            type="button"
            onClick={() => void checkSession()}
            className={styles.authOutlineBtn}
          >
            <RotateCcw size={13} aria-hidden="true" />
            <span>Kết nối lại</span>
          </button>
        ) : (
          <nav aria-label="Tài khoản" className={styles.authLinks}>
            <Link href="/login" className={styles.authOutlineBtn}>
              <LogIn size={13} aria-hidden="true" />
              <span>Đăng nhập</span>
            </Link>
            <Link href="/register" className={styles.authPrimaryBtn}>
              <UserPlus size={13} aria-hidden="true" />
              <span>Đăng ký</span>
            </Link>
          </nav>
        )}
      </div>

      {alertMessage && (
        <div role="alert" className={styles.authAlertBar}>
          <div className={styles.authAlertInner}>
            <span className={styles.authAlertText}>
              <AlertCircle size={16} style={{ flexShrink: 0 }} aria-hidden="true" />
              <span>{alertMessage}</span>
            </span>
            {logoutError && user ? (
              <button
                type="button"
                onClick={handleLogout}
                disabled={loggingOut}
                className={styles.authAlertRetry}
              >
                <RotateCcw size={14} aria-hidden="true" />
                <span>Thử lại</span>
              </button>
            ) : status === 'unavailable' ? (
              <button
                type="button"
                onClick={() => void checkSession()}
                className={styles.authAlertRetry}
              >
                <RotateCcw size={14} aria-hidden="true" />
                <span>Thử lại</span>
              </button>
            ) : null}
          </div>
        </div>
      )}
    </>
  );
}
