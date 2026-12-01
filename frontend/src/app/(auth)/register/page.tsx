import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AuthForm } from '@/components/AuthForm';

export const metadata: Metadata = {
  title: 'Đăng ký tài khoản | Library',
  description: 'Tạo tài khoản độc giả miễn phí tại Library.',
  robots: { index: false, follow: false },
};

export default function RegisterPage() {
  return (
    <Suspense fallback={<main className="container" style={{ paddingBlock: 'var(--space-6)' }}>Đang tải…</main>}>
      <AuthForm mode="register" />
    </Suspense>
  );
}
