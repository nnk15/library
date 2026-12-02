'use client';

import { AlertCircle, CheckCircle2, Save } from 'lucide-react';
import { useState } from 'react';
import copy from '@/content/pages-and-copy.json';
import { ApiClientError } from '@/lib/api-client';
import type { UserDto } from '@/lib/auth-client';
import styles from './AdminShell.module.css';

interface ProfileFormPanelProps {
  user: UserDto;
  onSave: (displayName: string) => Promise<UserDto>;
  onUpdated: (updated: UserDto) => void;
}

export function ProfileFormPanel({ user, onSave, onUpdated }: ProfileFormPanelProps) {
  const [displayName, setDisplayName] = useState(user.displayName);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError(null);
    setSuccess(null);
    const trimmed = displayName.trim().normalize('NFC');
    if (!trimmed || trimmed.length > 100) {
      setError('Tên hiển thị phải từ 1 đến 100 ký tự.');
      return;
    }
    setSaving(true);
    try {
      const updated = await onSave(trimmed);
      setDisplayName(updated.displayName);
      onUpdated(updated);
      setSuccess(copy.ui_copy.toasts.profile_saved);
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể cập nhật hồ sơ lúc này.');
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className={styles.card}>
      <h1>Hồ sơ cá nhân</h1>
      <p className={styles.pageSubtitle} style={{ marginBottom: 'var(--space-5)' }}>
        Cập nhật tên hiển thị của tài khoản (MVP không cho phép tự đổi email hoặc vai trò).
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
          <label htmlFor="profile-email" className={styles.label}>
            Email
          </label>
          <input id="profile-email" type="email" value={user.email} disabled className={styles.input} />
        </div>

        <div className={styles.field}>
          <label htmlFor="profile-name" className={styles.label}>
            Tên hiển thị <span aria-hidden="true">*</span>
          </label>
          <input
            id="profile-name"
            type="text"
            required
            maxLength={100}
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            className={styles.input}
          />
        </div>

        <div className={styles.formActions}>
          <button type="submit" disabled={saving} className={styles.btnPrimary}>
            <Save size={16} aria-hidden="true" />
            <span>{saving ? 'Đang lưu…' : 'Lưu thay đổi'}</span>
          </button>
        </div>
      </form>
    </section>
  );
}
