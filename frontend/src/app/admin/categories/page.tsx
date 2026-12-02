import type { Metadata } from 'next';
import { Suspense } from 'react';
import { AdminCategoriesList } from '@/components/AdminCategoriesList';

export const metadata: Metadata = {
  title: 'Quản lý thể loại | Library Admin',
  description: 'Danh sách và quản lý thể loại văn học của thư viện Library.',
  robots: { index: false, follow: false },
};

export default function AdminCategoriesPage() {
  return (
    <Suspense fallback={<main className="container" style={{ paddingBlock: 'var(--space-6)' }}>Đang tải…</main>}>
      <AdminCategoriesList />
    </Suspense>
  );
}
