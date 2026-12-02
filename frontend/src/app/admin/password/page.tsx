import type { Metadata } from 'next';
import { AdminPasswordClient } from '@/components/AdminPasswordClient';

export const metadata: Metadata = {
  title: 'Đổi mật khẩu quản trị — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default function AdminPasswordPage() {
  return <AdminPasswordClient />;
}
