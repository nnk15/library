'use client';

import { AlertCircle, CheckCircle2, Eye, EyeOff, Lock, LogIn, ShieldCheck, UserPlus } from 'lucide-react';
import Link from 'next/link';
import { useRouter, useSearchParams } from 'next/navigation';
import { useEffect, useState } from 'react';
import { ApiClientError } from '@/lib/api-client';
import { getAuthOptions, getSessionState, loginUser, logoutUser, registerUser, startGoogle, type AuthOptions, type UserDto } from '@/lib/auth-client';
import { safeNextPath } from '@/lib/auth-redirect';
import { loginSchema, registerSchema } from '@/lib/auth-schemas';
import { ThemeToggle } from './ThemeToggle';
import styles from './AuthForm.module.css';

export type AuthFormMode = 'login' | 'register' | 'admin-login';

interface AuthFormProps {
  mode: AuthFormMode;
}

export function AuthForm({ mode }: AuthFormProps) {
  const router = useRouter();
  const searchParams = useSearchParams();
  const rawNext = searchParams.get('next');
  const justRegistered = searchParams.get('registered') === '1';
  const pendingVerification = searchParams.get('verification') === '1';
  const googleFailed = searchParams.get('google') === 'error';

  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);

  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [checkingSession, setCheckingSession] = useState(true);
  const [wrongPortalUser, setWrongPortalUser] = useState<UserDto | null>(null);
  const [options, setOptions] = useState<AuthOptions | null>(null);
  const [needsVerification, setNeedsVerification] = useState(false);
  const [openingGoogle, setOpeningGoogle] = useState(false);

  useEffect(() => {
    let active = true;
    getAuthOptions().then((result) => {
      if (active) setOptions(result);
    }).catch(() => {});
    getSessionState()
      .then((state) => {
        if (!active) return;
        if (state.lockedNotice) {
          setFormError(state.lockedNotice);
        } else if (state.status === 'unavailable' && state.errorMessage) {
          setFormError(state.errorMessage);
        }
        if (state.status === 'authenticated' && state.user) {
          if (mode === 'admin-login' && state.user.role !== 'admin') {
            setWrongPortalUser(state.user);
            setCheckingSession(false);
            return;
          }
          const destination = safeNextPath(rawNext, state.user.role);
          router.replace(destination);
          return;
        }
        setCheckingSession(false);
      })
      .catch(() => {
        if (active) setCheckingSession(false);
      });
    return () => {
      active = false;
    };
  }, [mode, rawNext, router]);

  async function handleLogoutWrongPortal() {
    setSubmitting(true);
    try {
      await logoutUser();
      setWrongPortalUser(null);
      setFormError(null);
    } catch {
      setFormError('Không thể đăng xuất lúc này. Vui lòng thử lại.');
    } finally {
      setSubmitting(false);
    }
  }

  async function handleSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setFormError(null);
    setFieldErrors({});
    setNeedsVerification(false);

    if (mode === 'register') {
      const parsed = registerSchema.safeParse({
        displayName,
        email,
        password,
        confirmPassword,
      });
      if (!parsed.success) {
        const nextErrors: Record<string, string> = {};
        for (const issue of parsed.error.issues) {
          const key = String(issue.path[0] ?? 'form');
          if (!nextErrors[key]) {
            nextErrors[key] = issue.message;
          }
        }
        setFieldErrors(nextErrors);
        return;
      }

      setSubmitting(true);
      try {
        const result = await registerUser({
          displayName: parsed.data.displayName,
          email: parsed.data.email,
          password: parsed.data.password,
        });
        const feedback = 'emailVerificationRequired' in result ? 'verification=1' : 'registered=1';
        router.push(`/login?${feedback}`);
      } catch (err) {
        handleApiError(err);
      } finally {
        setSubmitting(false);
      }
      return;
    }

    const parsed = loginSchema.safeParse({ email, password });
    if (!parsed.success) {
      const nextErrors: Record<string, string> = {};
      for (const issue of parsed.error.issues) {
        const key = String(issue.path[0] ?? 'form');
        if (!nextErrors[key]) {
          nextErrors[key] = issue.message;
        }
      }
      setFieldErrors(nextErrors);
      return;
    }

    setSubmitting(true);
    try {
      const user = await loginUser(parsed.data, mode === 'admin-login');
      const destination = safeNextPath(rawNext, user.role);
      router.replace(destination);
      router.refresh();
    } catch (err) {
      handleApiError(err);
    } finally {
      setSubmitting(false);
    }
  }

  function handleApiError(err: unknown) {
    if (err instanceof ApiClientError) {
      setNeedsVerification(err.code === 'EMAIL_VERIFICATION_REQUIRED');
      if (err.fields) {
        const mapped: Record<string, string> = {};
        for (const [key, messages] of Object.entries(err.fields)) {
          if (messages.length > 0) {
            mapped[key] = messages[0];
          }
        }
        setFieldErrors(mapped);
      }
      setFormError(err.message);
      return;
    }
    setFormError('Không thể kết nối tới máy chủ. Vui lòng thử lại.');
  }

  async function handleGoogleLogin() {
    setOpeningGoogle(true);
    setFormError(null);
    try {
      await startGoogle('login', safeNextPath(rawNext, 'reader'));
    } catch (err) {
      handleApiError(err);
      setOpeningGoogle(false);
    }
  }

  const isRegister = mode === 'register';
  const isAdminLogin = mode === 'admin-login';

  const heading = isRegister
    ? 'Tạo tài khoản độc giả'
    : isAdminLogin
      ? 'Đăng nhập quản trị'
      : 'Đăng nhập Library';

  const subtitle = isRegister
    ? 'Lưu sách vào tủ cá nhân và tiếp tục đọc từ chương gần nhất.'
    : isAdminLogin
      ? 'Khu vực dành riêng cho tài khoản Quản trị viên.'
      : 'Chào mừng trở lại. Bạn vẫn có thể đọc miễn phí mọi chương công khai mà không cần đăng nhập.';

  return (
    <div className={`container ${styles.authShell}`}>
      <header className={styles.topBar}>
        <Link href="/" className={styles.brand}>
          LIBRARY
        </Link>
        <ThemeToggle />
      </header>

      <main className={styles.cardWrap}>
        <section className={styles.card} aria-labelledby="auth-heading">
          {isAdminLogin && (
            <div className={styles.badge}>
              <ShieldCheck size={14} aria-hidden="true" />
              <span>Cổng Quản trị (Admin)</span>
            </div>
          )}

          <h1 id="auth-heading" className={styles.title}>
            {heading}
          </h1>
          <p className={styles.subtitle}>{subtitle}</p>

          {checkingSession ? (
            <p className={styles.subtitle} role="status">
              Đang kiểm tra phiên đăng nhập…
            </p>
          ) : wrongPortalUser ? (
            <div>
              <div className={`${styles.alert} ${styles.alertError}`} role="alert">
                <AlertCircle size={18} className={styles.alertIcon} aria-hidden="true" />
                <div>
                  Bạn đang đăng nhập bằng tài khoản Độc giả (<strong>{wrongPortalUser.email}</strong>) và không có quyền truy cập khu vực Quản trị.
                </div>
              </div>
              <div style={{ display: 'flex', gap: 'var(--space-3)', flexWrap: 'wrap' }}>
                <Link href="/" className={styles.secondaryBtn}>
                  Về Trang chủ
                </Link>
                <button
                  type="button"
                  onClick={handleLogoutWrongPortal}
                  disabled={submitting}
                  className={styles.submitBtn}
                  style={{ width: 'auto', flex: 1 }}
                >
                  {submitting ? 'Đang xử lý…' : 'Đăng xuất để đổi tài khoản'}
                </button>
              </div>
            </div>
          ) : (
            <>
              {justRegistered && mode === 'login' && (
                <div className={`${styles.alert} ${styles.alertSuccess}`} role="status">
                  <CheckCircle2 size={18} className={styles.alertIcon} aria-hidden="true" />
                  <span>Tạo tài khoản thành công! Vui lòng đăng nhập để bắt đầu.</span>
                </div>
              )}

              {pendingVerification && mode === 'login' && (
                <div className={`${styles.alert} ${styles.alertSuccess}`} role="status">
                  <CheckCircle2 size={18} className={styles.alertIcon} aria-hidden="true" />
                  <span>Hãy kiểm tra hộp thư để xác minh tài khoản mới. Nếu chưa nhận được thư, bạn có thể yêu cầu liên kết mới bên dưới.</span>
                </div>
              )}

              {googleFailed && !formError && (
                <div className={`${styles.alert} ${styles.alertError}`} role="alert">
                  <AlertCircle size={18} className={styles.alertIcon} aria-hidden="true" />
                  <span>Không thể đăng nhập bằng Google. Nếu đã có tài khoản Library, hãy đăng nhập rồi liên kết Google trong Hồ sơ cá nhân.</span>
                </div>
              )}

              {formError && (
                <div className={`${styles.alert} ${styles.alertError}`} role="alert">
                  <AlertCircle size={18} className={styles.alertIcon} aria-hidden="true" />
                  <span>{formError}</span>
                </div>
              )}

              <form onSubmit={handleSubmit} className={styles.form} noValidate>
                {isRegister && (
                  <div className={styles.field}>
                    <label htmlFor="auth-display-name" className={styles.label}>
                      Tên hiển thị
                    </label>
                    <input
                      id="auth-display-name"
                      name="displayName"
                      type="text"
                      autoComplete="name"
                      maxLength={100}
                      value={displayName}
                      onChange={(e) => setDisplayName(e.target.value)}
                      className={`${styles.input} ${fieldErrors.displayName ? styles.inputError : ''}`}
                      aria-invalid={Boolean(fieldErrors.displayName)}
                      aria-describedby={fieldErrors.displayName ? 'err-display-name' : undefined}
                      placeholder="Ví dụ: Minh Thư"
                      disabled={submitting}
                    />
                    {fieldErrors.displayName && (
                      <span id="err-display-name" className={styles.fieldError} role="alert">
                        <AlertCircle size={14} aria-hidden="true" />
                        <span>{fieldErrors.displayName}</span>
                      </span>
                    )}
                  </div>
                )}

                <div className={styles.field}>
                  <label htmlFor="auth-email" className={styles.label}>
                    Email
                  </label>
                  <input
                    id="auth-email"
                    name="email"
                    type="email"
                    autoComplete="email"
                    maxLength={254}
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    className={`${styles.input} ${fieldErrors.email ? styles.inputError : ''}`}
                    aria-invalid={Boolean(fieldErrors.email)}
                    aria-describedby={fieldErrors.email ? 'err-email' : undefined}
                    placeholder="ban@example.com"
                    disabled={submitting}
                  />
                  {fieldErrors.email && (
                    <span id="err-email" className={styles.fieldError} role="alert">
                      <AlertCircle size={14} aria-hidden="true" />
                      <span>{fieldErrors.email}</span>
                    </span>
                  )}
                </div>

                <div className={styles.field}>
                  <label htmlFor="auth-password" className={styles.label}>
                    Mật khẩu
                  </label>
                  <div className={styles.inputWrap}>
                    <input
                      id="auth-password"
                      name="password"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete={isRegister ? 'new-password' : 'current-password'}
                      maxLength={128}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      className={`${styles.input} ${styles.inputWithToggle} ${fieldErrors.password ? styles.inputError : ''}`}
                      aria-invalid={Boolean(fieldErrors.password)}
                      aria-describedby={
                        fieldErrors.password ? 'err-password' : isRegister ? 'hint-password' : undefined
                      }
                      placeholder={isRegister ? 'Tối thiểu 8 ký tự' : 'Nhập mật khẩu'}
                      disabled={submitting}
                    />
                    <button
                      type="button"
                      className={styles.toggleBtn}
                      onClick={() => setShowPassword((prev) => !prev)}
                      aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                    >
                      {showPassword ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
                    </button>
                  </div>
                  {isRegister && !fieldErrors.password && (
                    <span id="hint-password" className={styles.hint}>
                      Từ 8 đến 128 ký tự; tránh mật khẩu phổ biến hoặc trùng email.
                    </span>
                  )}
                  {fieldErrors.password && (
                    <span id="err-password" className={styles.fieldError} role="alert">
                      <AlertCircle size={14} aria-hidden="true" />
                      <span>{fieldErrors.password}</span>
                    </span>
                  )}
                </div>

                {isRegister && (
                  <div className={styles.field}>
                    <label htmlFor="auth-confirm-password" className={styles.label}>
                      Xác nhận mật khẩu
                    </label>
                    <input
                      id="auth-confirm-password"
                      name="confirmPassword"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      maxLength={128}
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      className={`${styles.input} ${fieldErrors.confirmPassword ? styles.inputError : ''}`}
                      aria-invalid={Boolean(fieldErrors.confirmPassword)}
                      aria-describedby={fieldErrors.confirmPassword ? 'err-confirm-password' : undefined}
                      placeholder="Nhập lại mật khẩu"
                      disabled={submitting}
                    />
                    {fieldErrors.confirmPassword && (
                      <span id="err-confirm-password" className={styles.fieldError} role="alert">
                        <AlertCircle size={14} aria-hidden="true" />
                        <span>{fieldErrors.confirmPassword}</span>
                      </span>
                    )}
                  </div>
                )}

                <button type="submit" disabled={submitting || openingGoogle} className={styles.submitBtn}>
                  {isRegister ? (
                    <UserPlus size={18} aria-hidden="true" />
                  ) : isAdminLogin ? (
                    <Lock size={18} aria-hidden="true" />
                  ) : (
                    <LogIn size={18} aria-hidden="true" />
                  )}
                  <span>
                    {submitting
                      ? 'Đang xử lý…'
                      : isRegister
                        ? 'Đăng ký tài khoản'
                        : isAdminLogin
                          ? 'Đăng nhập Quản trị'
                          : 'Đăng nhập'}
                  </span>
                </button>
              </form>

              {!isAdminLogin && options?.googleEnabled && (
                <button type="button" className={`${styles.secondaryBtn} ${styles.providerButton}`} onClick={handleGoogleLogin}
                  disabled={submitting || openingGoogle}>
                  {openingGoogle ? 'Đang mở Google…' : 'Tiếp tục với Google'}
                </button>
              )}

              <div className={styles.footerLinks}>
                {!isRegister && options?.emailEnabled && <Link href="/forgot-password">Quên mật khẩu?</Link>}
                {!isRegister && (options?.emailEnabled || needsVerification || pendingVerification) && (
                  <Link href="/verify-email">Gửi lại email xác minh</Link>
                )}
                {mode === 'login' && (
                  <div>
                    Chưa có tài khoản? <Link href="/register">Đăng ký ngay</Link>
                  </div>
                )}
                {mode === 'register' && (
                  <div>
                    Đã có tài khoản? <Link href="/login">Đăng nhập</Link>
                  </div>
                )}
                <div>
                  <Link href="/">← Quay về Trang chủ đọc sách</Link>
                </div>
              </div>
            </>
          )}
        </section>
      </main>
    </div>
  );
}
