import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AuthForm } from '@/components/AuthForm';

export const metadata: Metadata = {
  title: 'Đăng nhập quản trị | Library',
  description: 'Cổng đăng nhập dành riêng cho quản trị viên Library.',
  robots: { index: false, follow: false },
};

export default function AdminLoginPage() {
  return (
    <Suspense fallback={<main className="container" style={{ paddingBlock: 'var(--space-6)' }}>Đang tải…</main>}>
      <AuthForm mode="admin-login" />
    </Suspense>
  );
}
