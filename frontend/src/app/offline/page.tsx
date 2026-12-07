import Link from 'next/link';
import type { Metadata } from 'next';

export const metadata: Metadata = {
  title: 'Chương đã lưu | Library',
  robots: { index: false, follow: false },
};

export default function OfflinePage() {
  return (
    <main style={{ margin: 'auto', maxWidth: '48rem', padding: '2rem 1.5rem' }}>
      <h1>Chương đã lưu</h1>
      <p>Mở một chương khi có mạng để lưu bản đọc trên thiết bị. Nếu trình duyệt hỗ trợ đọc ngoại tuyến, các chương đã lưu sẽ xuất hiện tại đây.</p>
      <Link href="/books">Mở kho sách</Link>
    </main>
  );
}
