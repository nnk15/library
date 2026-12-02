import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AdminChaptersList } from '@/components/AdminChaptersList';

export const metadata: Metadata = {
  title: 'Quản lý chương — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default async function AdminBookChaptersPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return (
    <Suspense fallback={<div className="container" style={{ paddingBlock: '32px' }}>Đang tải danh sách chương…</div>}>
      <AdminChaptersList bookId={id} />
    </Suspense>
  );
}
