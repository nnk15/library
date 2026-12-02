'use client';

import { AlertCircle, CheckCircle2, KeyRound } from 'lucide-react';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import { ApiClientError } from '@/lib/api-client';
import styles from './AdminShell.module.css';

interface PasswordFormPanelProps {
  loginRedirectPath: string;
  onChangePassword: (currentPassword: string, newPassword: string) => Promise<void>;
}

export function PasswordFormPanel({
  loginRedirectPath,
  onChangePassword,
}: PasswordFormPanelProps) {
  const router = useRouter();
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string[]>>({});
  const [success, setSuccess] = useState<string | null>(null);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setFieldErrors({});
    setSuccess(null);

    if (!currentPassword) {
      setError('Vui lòng nhập mật khẩu hiện tại.');
      return;
    }
    if (newPassword.length < 8 || newPassword.length > 128) {
      setError('Mật khẩu mới phải từ 8 đến 128 ký tự.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setError('Xác nhận mật khẩu mới không khớp.');
      return;
    }

    setSaving(true);
    try {
      await onChangePassword(currentPassword, newPassword);
      setSuccess(copy.ui_copy.toasts.password_changed);
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setTimeout(() => {
        router.replace(loginRedirectPath);
      }, 1200);
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
        if (err.fields) setFieldErrors(err.fields);
      } else {
        setError('Không thể đổi mật khẩu lúc này. Vui lòng thử lại.');
      }
      setSaving(false);
    }
  }

  return (
    <section className={styles.card}>
      <h1>Đổi mật khẩu</h1>
      <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-5)' }}>
        Sau khi đổi mật khẩu thành công, toàn bộ các phiên đăng nhập cũ sẽ bị thu hồi ngay lập tức (BR-14) và bạn cần
        đăng nhập lại.
      </p>

      {error && (
        <div role="alert" className={`${styles.alert} ${styles.alertError}`}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
            <AlertCircle size={16} aria-hidden="true" />
            <span>{error}</span>
          </span>
        </div>
      )}

      {success && (
        <div role="status" aria-live="polite" className={`${styles.alert} ${styles.alertSuccess}`}>
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
            <CheckCircle2 size={16} aria-hidden="true" />
            <span>{success}</span>
          </span>
        </div>
      )}

      <form onSubmit={handleSubmit} className={styles.form}>
        <div className={styles.field}>
          <label htmlFor="pw-current" className={styles.label}>
            Mật khẩu hiện tại <span aria-hidden="true">*</span>
          </label>
          <input
            id="pw-current"
            type="password"
            autoComplete="current-password"
            required
            value={currentPassword}
            onChange={(e) => setCurrentPassword(e.target.value)}
            className={styles.input}
          />
        </div>

        <div className={styles.field}>
          <label htmlFor="pw-new" className={styles.label}>
            Mật khẩu mới <span aria-hidden="true">*</span>
          </label>
          <input
            id="pw-new"
            type="password"
            autoComplete="new-password"
            required
            minLength={8}
            maxLength={128}
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            className={`${styles.input} ${fieldErrors.newPassword ? styles.inputError : ''}`}
          />
          <span className={styles.hint}>Tối thiểu 8 ký tự, tối đa 128 ký tự, không dùng mật khẩu phổ biến dễ đoán (BR-02).</span>
          {fieldErrors.newPassword?.[0] && (
            <span className={styles.fieldError}>{fieldErrors.newPassword[0]}</span>
          )}
        </div>

        <div className={styles.field}>
          <label htmlFor="pw-confirm" className={styles.label}>
            Xác nhận mật khẩu mới <span aria-hidden="true">*</span>
          </label>
          <input
            id="pw-confirm"
            type="password"
            autoComplete="new-password"
            required
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
            className={styles.input}
          />
        </div>

        <div className={styles.formActions}>
          <button type="submit" disabled={saving} className={styles.btnPrimary}>
            <KeyRound size={16} aria-hidden="true" />
            <span>{saving ? 'Đang cập nhật…' : 'Đổi mật khẩu'}</span>
          </button>
        </div>
      </form>
    </section>
  );
}
