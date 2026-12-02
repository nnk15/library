import type { Metadata } from 'next';
import { AdminCategoryForm } from '@/components/AdminCategoryForm';

export const metadata: Metadata = {
  title: 'Chỉnh sửa thể loại | Library Admin',
  description: 'Cập nhật thông tin thể loại văn học trong hệ thống Library.',
  robots: { index: false, follow: false },
};

export default async function AdminEditCategoryPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  return <AdminCategoryForm mode="edit" categoryId={id} />;
}
