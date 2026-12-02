import type { Metadata } from 'next';
import { AdminChapterForm } from '@/components/AdminChapterForm';

export const metadata: Metadata = {
  title: 'Thêm chương mới — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default async function AdminChapterCreatePage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <AdminChapterForm mode="create" bookId={id} />;
}
