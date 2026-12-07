import type { Metadata } from 'next';
import { AdminBookImport } from '@/components/AdminBookImport';

export const metadata: Metadata = {
  title: 'Nhập sách từ tệp | Library',
  robots: { index: false, follow: false },
};

export default function AdminBookImportPage() {
  return <AdminBookImport />;
}
