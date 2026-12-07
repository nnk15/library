import type { Metadata } from 'next';
import { AccountRecoveryForm } from '@/components/AccountRecoveryForm';

export const metadata: Metadata = {
  title: 'Đặt lại mật khẩu | Library',
  robots: { index: false, follow: false },
  referrer: 'no-referrer',
};

export default function ResetPasswordPage() {
  return <AccountRecoveryForm mode="reset" />;
}
