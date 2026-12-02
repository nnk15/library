import type { Metadata } from 'next';
import { AdminCategoryForm } from '@/components/AdminCategoryForm';

export const metadata: Metadata = {
  title: 'Thêm thể loại | Library Admin',
  description: 'Tạo thể loại văn học mới trong hệ thống Library.',
  robots: { index: false, follow: false },
};

export default function AdminCreateCategoryPage() {
  return <AdminCategoryForm mode="create" />;
}
