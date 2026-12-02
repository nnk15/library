import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AdminBookForm } from '@/components/AdminBookForm';

export const metadata: Metadata = {
  title: 'Thêm sách mới — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default function AdminBookCreatePage() {
  return (
    <Suspense fallback={<div className="container" style={{ paddingBlock: '32px' }}>Đang tải biểu mẫu…</div>}>
      <AdminBookForm mode="create" />
    </Suspense>
  );
}
