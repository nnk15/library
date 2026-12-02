import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AdminBookForm } from '@/components/AdminBookForm';

export const metadata: Metadata = {
  title: 'Chỉnh sửa sách — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default async function AdminBookEditPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return (
    <Suspense fallback={<div className="container" style={{ paddingBlock: '32px' }}>Đang tải biểu mẫu…</div>}>
      <AdminBookForm mode="edit" bookId={id} />
    </Suspense>
  );
}
