import type { Metadata } from 'next';
import { AccountRecoveryForm } from '@/components/AccountRecoveryForm';

export const metadata: Metadata = {
  title: 'Quên mật khẩu | Library',
  robots: { index: false, follow: false },
};

export default function ForgotPasswordPage() {
  return <AccountRecoveryForm mode="forgot" />;
}
