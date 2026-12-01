import Link from 'next/link';
import copy from '@/content/pages-and-copy.json';

export default function NotFound() {
  return (
    <main className="container" style={{ paddingBlock: 'var(--space-8)', textAlign: 'center' }}>
      <h1 style={{ color: 'var(--color-primary)' }}>404</h1>
      <p style={{ color: 'var(--color-muted)', marginBottom: 'var(--space-5)' }}>
        {copy.ui_copy.exceptions['EX-02']}
      </p>
      <Link href="/">Về trang chủ</Link>
    </main>
  );
}
