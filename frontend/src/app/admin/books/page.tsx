import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AdminBooksList } from '@/components/AdminBooksList';

export const metadata: Metadata = {
  title: 'Quản lý sách — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default function AdminBooksPage() {
  return (
    <Suspense fallback={<div className="container" style={{ paddingBlock: '32px' }}>Đang tải danh sách sách…</div>}>
      <AdminBooksList />
    </Suspense>
  );
}
