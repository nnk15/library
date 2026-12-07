'use client';

import { useEffect, useState } from 'react';
import { updateReaderProfile } from '@/lib/account-client';
import { ApiClientError } from '@/lib/api-client';
import { getAuthOptions, sendAccountEmail, startGoogle, type AuthOptions, type UserDto } from '@/lib/auth-client';
import { AccountShell } from './AccountShell';
import { ProfileFormPanel } from './ProfileFormPanel';
import styles from './AdminShell.module.css';

export function AccountProfileClient() {
  return (
    <AccountShell>
      {(user, setUser) => (
        <>
          <ProfileFormPanel user={user} onSave={updateReaderProfile} onUpdated={setUser} />
          <ReaderSignInMethods user={user} />
        </>
      )}
    </AccountShell>
  );
}

function ReaderSignInMethods({ user }: { user: UserDto }) {
  const [options, setOptions] = useState<AuthOptions | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    getAuthOptions().then((result) => { if (active) setOptions(result); }).catch(() => {});
    const google = new URLSearchParams(window.location.search).get('google');
    if (google === 'linked') setNotice('Đã liên kết tài khoản Google.');
    if (google === 'error') setError('Không thể liên kết tài khoản Google. Vui lòng thử lại với tài khoản Google của bạn.');
    return () => { active = false; };
  }, []);

  async function run(action: 'verify' | 'google') {
    setBusy(true);
    setNotice('');
    setError('');
    try {
      if (action === 'google') {
        await startGoogle('link');
        return;
      }
      await sendAccountEmail('resend-verification', user.email);
      setNotice('Hãy kiểm tra hộp thư của bạn để xác minh email.');
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Không thể thực hiện lúc này. Vui lòng thử lại.');
    }
    setBusy(false);
  }

  if (!user.emailVerified && !user.googleLinked && !options?.emailEnabled && !options?.googleEnabled && !error) return null;

  return (
    <section className={styles.card} aria-labelledby="signin-methods" style={{ marginTop: 'var(--space-5)' }}>
      <h2 id="signin-methods">Bảo mật tài khoản</h2>
      {notice && <p role="status" className={`${styles.alert} ${styles.alertSuccess}`}>{notice}</p>}
      {error && <p role="alert" className={`${styles.alert} ${styles.alertError}`}>{error}</p>}
      {user.emailVerified && <p>Email đã được xác minh.</p>}
      {!user.emailVerified && options?.emailEnabled && (
        <div>
          <p>Xác minh email để bảo vệ tài khoản và nhận liên kết khôi phục mật khẩu.</p>
          <button type="button" className={styles.btnPrimary} disabled={busy} onClick={() => run('verify')}>
            Gửi email xác minh
          </button>
        </div>
      )}
      {user.googleLinked && <p>Tài khoản Google đã được liên kết.</p>}
      {!user.googleLinked && options?.googleEnabled && (
        <div>
          <p>Dùng tài khoản Google để đăng nhập vào hồ sơ Library hiện tại.</p>
          <button type="button" className={styles.btnPrimary} disabled={busy} onClick={() => run('google')}>
            Liên kết Google
          </button>
        </div>
      )}
    </section>
  );
}
