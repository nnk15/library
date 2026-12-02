import type { Metadata } from 'next';
import { AccountHistoryClient } from '@/components/AccountHistoryClient';

export const metadata: Metadata = {
  title: 'Lịch sử đọc | Library',
  robots: { index: false, follow: false },
};

export default function AccountHistoryPage() {
  return <AccountHistoryClient />;
}
