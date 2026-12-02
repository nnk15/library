import type { Metadata } from 'next';
import { AccountPasswordClient } from '@/components/AccountPasswordClient';

export const metadata: Metadata = {
  title: 'Đổi mật khẩu | Library',
  robots: { index: false, follow: false },
};

export default function AccountPasswordPage() {
  return <AccountPasswordClient />;
}
