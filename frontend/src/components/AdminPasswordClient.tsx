'use client';

import { changeAdminPassword } from '@/lib/admin-client';
import { AdminShell } from './AdminShell';
import { PasswordFormPanel } from './PasswordFormPanel';

export function AdminPasswordClient() {
  return (
    <AdminShell>
      {() => (
        <PasswordFormPanel
          loginRedirectPath="/admin/login"
          onChangePassword={changeAdminPassword}
        />
      )}
    </AdminShell>
  );
}
