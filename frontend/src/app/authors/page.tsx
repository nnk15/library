import type { Metadata } from 'next';
import Link from 'next/link';
import { AuthorsDirectoryClient } from '@/components/AuthorsDirectoryClient';
import { PublicShell } from '@/components/PublicShell';
import { buildAuthorDirectory } from '@/lib/authors';
import { fetchAllPublishedBooksServer } from '@/lib/authors-server';

export const dynamic = 'force-dynamic';

export const metadata: Metadata = {
  title: 'Tác giả — Thư viện văn học | Library',
  description:
    'Khám phá tiểu sử, chân dung và các tác phẩm tiêu biểu của các nhà văn Việt Nam và thế giới đang có mặt trên Library.',
  alternates: { canonical: '/authors' },
};

export default async function AuthorsDirectoryPage() {
  const booksRes = await fetchAllPublishedBooksServer();

  if (!booksRes.ok) {
    return (
      <PublicShell>
        <div
          role="alert"
          style={{
            padding: 'var(--space-5)',
            borderRadius: 'var(--radius-md)',
            background: 'var(--color-danger-bg)',
            color: 'var(--color-danger)',
            border: '1px solid var(--color-danger)',
          }}
        >
          {booksRes.message}
        </div>
      </PublicShell>
    );
  }

  const authors = buildAuthorDirectory(booksRes.data);

  return (
    <PublicShell>
      <nav
        aria-label="Breadcrumb"
        style={{
          fontSize: 'var(--text-small)',
          color: 'var(--color-muted)',
          marginBottom: 'var(--space-4)',
        }}
      >
        <Link href="/">Trang chủ</Link>
        <span aria-hidden="true"> / </span>
        <span>Tác giả</span>
      </nav>

      <header style={{ marginBottom: 'var(--space-5)' }}>
        <h1 style={{ margin: '0 0 var(--space-2)' }}>Tác giả văn học</h1>
        <p style={{ margin: 0, color: 'var(--color-muted)', maxWidth: '68ch', lineHeight: 1.6 }}>
          Tìm hiểu chân dung, tiểu sử và phong cách sáng tác của <strong>{authors.length}</strong> tác giả Việt Nam
          và quốc tế cùng toàn bộ các tác phẩm đã công bố trên thư viện.
        </p>
      </header>

      <AuthorsDirectoryClient authors={authors} />
    </PublicShell>
  );
}
