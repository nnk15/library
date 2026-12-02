import type { Metadata } from 'next';
import { AccountBookshelfClient } from '@/components/AccountBookshelfClient';

export const metadata: Metadata = {
  title: 'Tủ sách cá nhân | Library',
  robots: { index: false, follow: false },
};

export default function AccountBookshelfPage() {
  return <AccountBookshelfClient />;
}
