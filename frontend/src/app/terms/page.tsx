import type { Metadata } from 'next';
import copy from '@/content/pages-and-copy.json';
import { SystemStaticPage } from '@/components/SystemStaticPage';

export const metadata: Metadata = {
  title: `${copy.system_pages.terms.title} | Library`,
  description: 'Điều khoản sử dụng dự án thư viện đọc sách trực tuyến Library.',
  alternates: { canonical: '/terms' },
};

export default function TermsPage() {
  return <SystemStaticPage title={copy.system_pages.terms.title} body={copy.system_pages.terms.body} />;
}
