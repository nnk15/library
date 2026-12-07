import type { Metadata } from 'next';
import { AdminFeedbackClient } from '@/components/AdminFeedbackClient';

export const metadata: Metadata = {
  title: 'Kiểm duyệt bình luận | Library',
  robots: { index: false, follow: false },
};

export default function AdminFeedbackPage() {
  return <AdminFeedbackClient />;
}
