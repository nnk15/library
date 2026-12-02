import type { Metadata } from 'next';
import { AccountProfileClient } from '@/components/AccountProfileClient';

export const metadata: Metadata = {
  title: 'Hồ sơ cá nhân | Library',
  robots: { index: false, follow: false },
};

export default function AccountProfilePage() {
  return <AccountProfileClient />;
}
