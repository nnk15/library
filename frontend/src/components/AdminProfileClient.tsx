'use client';

import { updateAdminProfile } from '@/lib/admin-client';
import { AdminShell } from './AdminShell';
import { ProfileFormPanel } from './ProfileFormPanel';

export function AdminProfileClient() {
  return (
    <AdminShell>
      {(user) => (
        <ProfileFormPanel user={user} onSave={updateAdminProfile} onUpdated={() => {}} />
      )}
    </AdminShell>
  );
}
