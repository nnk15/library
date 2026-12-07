import type { Metadata } from 'next';
import { AccountReadingNotesClient } from '@/components/AccountReadingNotesClient';

export const metadata: Metadata = {
  title: 'Ghi chú đọc sách | Library',
  robots: { index: false, follow: false },
};

export default function AccountReadingNotesPage() {
  return <AccountReadingNotesClient />;
}
