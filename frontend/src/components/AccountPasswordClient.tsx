'use client';

import { changeReaderPassword } from '@/lib/account-client';
import { AccountShell } from './AccountShell';
import { PasswordFormPanel } from './PasswordFormPanel';

export function AccountPasswordClient() {
  return (
    <AccountShell>
      {() => (
        <PasswordFormPanel loginRedirectPath="/login" onChangePassword={changeReaderPassword} />
      )}
    </AccountShell>
  );
}
