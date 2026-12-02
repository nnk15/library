import type { Metadata } from 'next';
import copy from '@/content/pages-and-copy.json';
import { SystemStaticPage } from '@/components/SystemStaticPage';

export const metadata: Metadata = {
  title: `${copy.system_pages.credits.title} | Library`,
  description: 'Thông tin nguồn nội dung, tác phẩm mẫu và giấy phép sử dụng tại Library.',
  alternates: { canonical: '/credits' },
};

export default function CreditsPage() {
  return <SystemStaticPage title={copy.system_pages.credits.title} body={copy.system_pages.credits.body} />;
}
