'use client';

import { useEffect } from 'react';
import { registerOfflineReader } from '@/lib/reader-offline';

export function PwaRegistration() {
  useEffect(() => { void registerOfflineReader(); }, []);
  return null;
}
