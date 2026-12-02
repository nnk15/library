import type { Metadata } from 'next';
import { AdminUsersList } from '@/components/AdminUsersList';

export const metadata: Metadata = {
  title: 'Quản lý độc giả — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default function AdminUsersPage() {
  return <AdminUsersList />;
}
