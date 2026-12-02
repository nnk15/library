import type { Metadata } from 'next';
import copy from '@/content/pages-and-copy.json';
import { SystemStaticPage } from '@/components/SystemStaticPage';

export const metadata: Metadata = {
  title: `${copy.system_pages.about.title} | Library`,
  description: copy.seo_templates.home.description,
  alternates: { canonical: '/about' },
};

export default function AboutPage() {
  return <SystemStaticPage title={copy.system_pages.about.title} body={copy.system_pages.about.body} />;
}
