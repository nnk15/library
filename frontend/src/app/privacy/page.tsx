import type { Metadata } from 'next';
import copy from '@/content/pages-and-copy.json';
import { SystemStaticPage } from '@/components/SystemStaticPage';

export const metadata: Metadata = {
  title: `${copy.system_pages.privacy.title} | Library`,
  description: 'Chính sách quyền riêng tư và lưu trữ dữ liệu tối thiểu tại Library.',
  alternates: { canonical: '/privacy' },
};

export default function PrivacyPage() {
  return <SystemStaticPage title={copy.system_pages.privacy.title} body={copy.system_pages.privacy.body} />;
}
