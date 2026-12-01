import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AuthForm } from '@/components/AuthForm';

export const metadata: Metadata = {
  title: 'Đăng nhập | Library',
  description: 'Đăng nhập vào tài khoản Library để lưu sách và tiếp tục đọc.',
  robots: { index: false, follow: false },
};

export default function LoginPage() {
  return (
    <Suspense fallback={<main className="container" style={{ paddingBlock: 'var(--space-6)' }}>Đang tải…</main>}>
      <AuthForm mode="login" />
    </Suspense>
  );
}
