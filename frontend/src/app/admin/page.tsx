import type { Metadata } from 'next';
import { AdminHomeClient } from '@/components/AdminHomeClient';

export const metadata: Metadata = {
  title: 'Trang quản trị | Library',
  description: 'Khu vực quản trị thư viện trực tuyến Library.',
  robots: { index: false, follow: false },
};

export default function AdminHomePage() {
  return <AdminHomeClient />;
}
