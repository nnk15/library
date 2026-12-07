import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import copy from '@/content/pages-and-copy.json';
import { BookFeedback } from '@/components/BookFeedback';
import { ChapterReaderClient } from '@/components/ChapterReaderClient';
import { PublicShell } from '@/components/PublicShell';
import type { PublicChapterReadDto } from '@/lib/public-types';
import { fetchBackendServer } from '@/lib/server-api';

export const dynamic = 'force-dynamic';

export async function generateMetadata({
  params,
}: {
  params: Promise<{ bookSlug: string; chapterSlug: string }>;
}): Promise<Metadata> {
  const { bookSlug, chapterSlug } = await params;
  const res = await fetchBackendServer<PublicChapterReadDto>(
    `/api/v1/books/${encodeURIComponent(bookSlug)}/chapters/${encodeURIComponent(chapterSlug)}`,
  );
  if (!res.ok) {
    return {
      title: 'Không tìm thấy chương | Library',
      robots: { index: false, follow: false },
    };
  }
  const ch = res.data;
  return {
    title: copy.seo_templates.chapter_read.title
      .replace('{chapterTitle}', ch.title)
      .replace('{bookTitle}', ch.bookTitle),
    description: copy.seo_templates.chapter_read.description
      .replace('{chapterTitle}', ch.title)
      .replace('{bookTitle}', ch.bookTitle)
      .replace('{authorName}', ch.authorName),
    alternates: {
      canonical: `/books/${encodeURIComponent(ch.bookSlug)}/chapters/${encodeURIComponent(ch.chapterSlug)}`,
    },
  };
}

export default async function ChapterReadPage({
  params,
}: {
  params: Promise<{ bookSlug: string; chapterSlug: string }>;
}) {
  const { bookSlug, chapterSlug } = await params;

  // Architecture v1.3 §2.3: Validate published book & chapter BEFORE streaming -> real HTTP 404
  const res = await fetchBackendServer<PublicChapterReadDto>(
    `/api/v1/books/${encodeURIComponent(bookSlug)}/chapters/${encodeURIComponent(chapterSlug)}`,
  );

  if (!res.ok && res.status === 404) {
    notFound();
  }

  if (!res.ok) {
    return (
      <PublicShell>
        <div
          data-library-chapter-unavailable="true"
          role="alert"
          style={{
            padding: 'var(--space-5)',
            borderRadius: 'var(--radius-md)',
            background: 'var(--color-danger-bg)',
            color: 'var(--color-danger)',
            border: '1px solid var(--color-danger)',
          }}
        >
          {res.message}
        </div>
      </PublicShell>
    );
  }

  const chapter = res.data;

  return (
    <PublicShell showSidebar={false}>
      {/* Breadcrumb (§2.2.3: Trang chủ -> Kho sách -> Tên sách -> Chương) */}
      <nav aria-label="Breadcrumb" style={{ fontSize: 'var(--text-small)', color: 'var(--color-muted)', marginBottom: 'var(--space-4)' }}>
        <Link href="/">Trang chủ</Link>
        <span aria-hidden="true"> / </span>
        <Link href="/books">Kho sách</Link>
        <span aria-hidden="true"> / </span>
        <Link href={`/books/${encodeURIComponent(chapter.bookSlug)}`}>{chapter.bookTitle}</Link>
        <span aria-hidden="true"> / </span>
        <span>Chương {chapter.chapterNumber}</span>
      </nav>

      <ChapterReaderClient key={chapter.id} chapter={chapter} />
      <BookFeedback key={`feedback-${chapter.id}`} bookId={chapter.bookId} chapterId={chapter.id} />
    </PublicShell>
  );
}
