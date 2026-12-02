'use client';

import { updateReaderProfile } from '@/lib/account-client';
import { AccountShell } from './AccountShell';
import { ProfileFormPanel } from './ProfileFormPanel';

export function AccountProfileClient() {
  return (
    <AccountShell>
      {(user, setUser) => (
        <ProfileFormPanel user={user} onSave={updateReaderProfile} onUpdated={setUser} />
      )}
    </AccountShell>
  );
}
