import type { Metadata } from 'next';
import { AccountRecoveryForm } from '@/components/AccountRecoveryForm';

export const metadata: Metadata = {
  title: 'Xác minh email | Library',
  robots: { index: false, follow: false },
  referrer: 'no-referrer',
};

export default function VerifyEmailPage() {
  return <AccountRecoveryForm mode="verify" />;
}
