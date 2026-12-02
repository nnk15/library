import type { Metadata } from 'next';
import { AdminChapterForm } from '@/components/AdminChapterForm';

export const metadata: Metadata = {
  title: 'Chỉnh sửa chương — Quản trị LIBRARY',
  robots: { index: false, follow: false },
};

export default async function AdminChapterEditPage({
  params,
}: {
  params: Promise<{ id: string; chapterId: string }>;
}) {
  const { id, chapterId } = await params;
  return <AdminChapterForm mode="edit" bookId={id} chapterId={chapterId} />;
}
