import type { Metadata } from 'next';
import { AdminProfileClient } from '@/components/AdminProfileClient';

export const metadata: Metadata = {
  title: 'Hồ sơ quản trị — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default function AdminProfilePage() {
  return <AdminProfileClient />;
}
