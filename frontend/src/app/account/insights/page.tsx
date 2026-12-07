import type { Metadata } from 'next';
import { ReadingInsightsClient } from '@/components/ReadingInsightsClient';

export const metadata: Metadata = {
  title: 'Thống kê đọc | Library',
  robots: { index: false, follow: false },
};

export default function ReadingInsightsPage() {
  return <ReadingInsightsClient />;
}
