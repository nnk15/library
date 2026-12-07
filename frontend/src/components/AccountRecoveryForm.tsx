'use client';

import Link from 'next/link';
import { useEffect, useState } from 'react';
import { ApiClientError } from '@/lib/api-client';
import { resetPassword, sendAccountEmail, verifyEmail } from '@/lib/auth-client';
import { ThemeToggle } from './ThemeToggle';
import styles from './AuthForm.module.css';

type Mode = 'forgot' | 'reset' | 'verify';

const titles: Record<Mode, string> = {
  forgot: 'Quên mật khẩu',
  reset: 'Đặt lại mật khẩu',
  verify: 'Xác minh email',
};

export function AccountRecoveryForm({ mode }: { mode: Mode }) {
  const [token, setToken] = useState('');
  const [ready, setReady] = useState(mode === 'forgot');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [complete, setComplete] = useState(false);

  useEffect(() => {
    if (mode === 'forgot') return;
    const received = new URLSearchParams(window.location.hash.slice(1)).get('token');
    if (received !== null) {
      setToken(received);
      window.history.replaceState(window.history.state, '', window.location.pathname + window.location.search);
    }
    setReady(true);
  }, [mode]);

  async function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    setMessage('');
    if (mode === 'reset' && password !== confirmPassword) {
      setError('Mật khẩu xác nhận chưa khớp.');
      return;
    }
    setBusy(true);
    try {
      if (mode === 'reset') {
        await resetPassword(token, password);
        setMessage('Đã đổi mật khẩu và đăng xuất các phiên hiện có. Bạn có thể đăng nhập bằng mật khẩu mới.');
        setComplete(true);
      } else if (mode === 'verify' && token) {
        await verifyEmail(token);
        setMessage('Email đã được xác minh.');
        setComplete(true);
      } else {
        await sendAccountEmail(mode === 'forgot' ? 'forgot-password' : 'resend-verification', email.trim());
        setMessage('Nếu địa chỉ email đủ điều kiện, Library sẽ gửi liên kết. Hãy kiểm tra cả thư mục thư rác.');
      }
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.fields?.password?.[0] ?? err.fields?.email?.[0] ?? err.fields?.token?.[0] ?? err.message);
      } else {
        setError('Không thể kết nối tới máy chủ. Vui lòng thử lại.');
      }
    } finally {
      setBusy(false);
    }
  }

  const requestsEmail = mode === 'forgot' || (mode === 'verify' && !token);
  const canSubmit = ready && !complete && (mode !== 'reset' || Boolean(token));
  const action = requestsEmail ? 'Gửi email' : mode === 'verify' ? 'Xác minh email' : 'Lưu mật khẩu mới';

  return (
    <div className={`container ${styles.authShell}`}>
      <header className={styles.topBar}>
        <Link href="/" className={styles.brand}>LIBRARY</Link>
        <ThemeToggle />
      </header>
      <main className={styles.cardWrap}>
        <section className={styles.card} aria-labelledby="recovery-title">
          <h1 id="recovery-title" className={styles.title}>{titles[mode]}</h1>
          {message && <p role="status" className={`${styles.alert} ${styles.alertSuccess}`}>{message}</p>}
          {error && <p role="alert" className={`${styles.alert} ${styles.alertError}`}>{error}</p>}
          {!ready && <p role="status">Đang kiểm tra liên kết…</p>}
          {ready && mode === 'reset' && !token && (
            <p className={styles.subtitle}>Mở liên kết đặt lại mật khẩu trong hộp thư của bạn.</p>
          )}
          {canSubmit && (
            <form onSubmit={handleSubmit} className={styles.form}>
              {requestsEmail && (
                <div className={styles.field}>
                  <label htmlFor="recovery-email" className={styles.label}>Email tài khoản</label>
                  <input id="recovery-email" type="email" autoComplete="email" required maxLength={254}
                    value={email} onChange={(event) => setEmail(event.target.value)} disabled={busy} className={styles.input} />
                </div>
              )}
              {mode === 'reset' && (
                <>
                  <div className={styles.field}>
                    <label htmlFor="recovery-password" className={styles.label}>Mật khẩu mới</label>
                    <input id="recovery-password" type="password" autoComplete="new-password" required minLength={8}
                      maxLength={128} value={password} onChange={(event) => setPassword(event.target.value)}
                      aria-describedby="recovery-password-hint" disabled={busy} className={styles.input} />
                    <span id="recovery-password-hint" className={styles.hint}>Từ 8 đến 128 ký tự.</span>
                  </div>
                  <div className={styles.field}>
                    <label htmlFor="recovery-confirm-password" className={styles.label}>Nhập lại mật khẩu mới</label>
                    <input id="recovery-confirm-password" type="password" autoComplete="new-password" required maxLength={128}
                      value={confirmPassword} onChange={(event) => setConfirmPassword(event.target.value)}
                      disabled={busy} className={styles.input} />
                  </div>
                </>
              )}
              {mode === 'verify' && token && (
                <p className={styles.subtitle}>Xác nhận để hoàn tất xác minh email cho tài khoản Library.</p>
              )}
              <button type="submit" disabled={busy} className={styles.submitBtn}>{busy ? 'Đang xử lý…' : action}</button>
            </form>
          )}
          <div className={styles.footerLinks}>
            {!complete && mode === 'reset' && <Link href="/forgot-password">Yêu cầu liên kết mới</Link>}
            {!complete && mode === 'verify' && token && (
              <button type="button" className={styles.secondaryBtn} disabled={busy} onClick={() => { setToken(''); setError(''); }}>
                Yêu cầu liên kết mới
              </button>
            )}
            <Link href="/login">Quay lại đăng nhập</Link>
          </div>
        </section>
      </main>
    </div>
  );
}
