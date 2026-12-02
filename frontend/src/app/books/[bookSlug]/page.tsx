import { BookOpen, ChevronLeft, ChevronRight, FileText, Info } from 'lucide-react';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import copy from '@/content/pages-and-copy.json';
import { BookCover } from '@/components/BookCover';
import { PublicShell } from '@/components/PublicShell';
import { LANGUAGE_LABELS, READING_STATUS_LABELS } from '@/lib/book-schemas';
import type { PublicBookDetailDto, PublicChapterItemDto } from '@/lib/public-types';
import { fetchBackendServer } from '@/lib/server-api';

export const dynamic = 'force-dynamic';

type RawSearchParams = Record<string, string | string[] | undefined>;

function truncateDescription(text: string, maxLen = 155): string {
  const clean = text.replace(/\s+/g, ' ').trim();
  if (clean.length <= maxLen) return clean;
  return `${clean.slice(0, maxLen - 1).trimEnd()}…`;
}

export async function generateMetadata({
  params,
}: {
  params: Promise<{ bookSlug: string }>;
}): Promise<Metadata> {
  const { bookSlug } = await params;
  const res = await fetchBackendServer<PublicBookDetailDto>(
    `/api/v1/books/${encodeURIComponent(bookSlug)}`,
  );
  if (!res.ok) {
    return {
      title: 'Không tìm thấy sách | Library',
      robots: { index: false, follow: false },
    };
  }
  const book = res.data;
  return {
    title: copy.seo_templates.book_detail.title
      .replace('{bookTitle}', book.title)
      .replace('{authorName}', book.authorName),
    description: truncateDescription(book.description, 155),
    alternates: { canonical: `/books/${encodeURIComponent(book.slug)}` },
  };
}

export default async function BookDetailPage({
  params,
  searchParams,
}: {
  params: Promise<{ bookSlug: string }>;
  searchParams: Promise<RawSearchParams>;
}) {
  const { bookSlug } = await params;
  const sp = await searchParams;
  const pageRaw = Array.isArray(sp.page) ? sp.page[0] : sp.page;
  const page = pageRaw ? Number(pageRaw) : 1;

  if (!Number.isInteger(page) || page < 1 || page > 10_000) {
    notFound();
  }

  // Architecture v1.3 §2.3: Verify public status BEFORE streaming so Next.js returns real HTTP 404
  const [bookRes, tocRes] = await Promise.all([
    fetchBackendServer<PublicBookDetailDto>(`/api/v1/books/${encodeURIComponent(bookSlug)}`),
    fetchBackendServer<PublicChapterItemDto[]>(
      `/api/v1/books/${encodeURIComponent(bookSlug)}/chapters?page=${page}&pageSize=50`,
    ),
  ]);

  if (!bookRes.ok && bookRes.status === 404) {
    notFound();
  }
  if (!tocRes.ok && tocRes.status === 404) {
    notFound();
  }

  if (!bookRes.ok) {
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
          {bookRes.message}
        </div>
      </PublicShell>
    );
  }

  const book = bookRes.data;
  const chapters = tocRes.ok ? tocRes.data : [];
  const tocPagination = tocRes.ok ? tocRes.pagination : undefined;

  return (
    <PublicShell>
      {/* Breadcrumb (§2.2.3: Trang chủ -> Kho sách -> Tên sách) */}
      <nav aria-label="Breadcrumb" style={{ fontSize: 'var(--text-small)', color: 'var(--color-muted)', marginBottom: 'var(--space-4)' }}>
        <Link href="/">Trang chủ</Link>
        <span aria-hidden="true"> / </span>
        <Link href="/books">Kho sách</Link>
        <span aria-hidden="true"> / </span>
        <span>{book.title}</span>
      </nav>

      {/* Book Header Card */}
      <section
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))',
          gap: 'var(--space-6)',
          background: 'var(--color-surface)',
          border: '1px solid var(--color-border-subtle)',
          borderRadius: 'var(--radius-lg)',
          padding: 'var(--space-5)',
          boxShadow: 'var(--shadow-sm)',
          marginBottom: 'var(--space-6)',
        }}
      >
        <div style={{ maxWidth: '240px', width: '100%', marginInline: 'auto' }}>
          <BookCover
            title={book.title}
            authorName={book.authorName}
            language={book.language}
            coverImageUrl={book.coverImageUrl}
            variant="card"
          />
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
          <h1 style={{ margin: 0 }}>{book.title}</h1>
          <p style={{ margin: 0, color: 'var(--color-muted)' }}>
            Tác giả:{' '}
            <Link href={`/books?q=${encodeURIComponent(book.authorName)}`} style={{ fontWeight: 600 }}>
              {book.authorName}
            </Link>
          </p>

          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            <span
              style={{
                padding: '3px 10px',
                borderRadius: 'var(--radius-pill)',
                background: 'var(--color-info-bg)',
                color: 'var(--color-info)',
                fontSize: 'var(--text-meta)',
                fontWeight: 600,
              }}
            >
              {READING_STATUS_LABELS[book.readingStatus]}
            </span>
            <span
              style={{
                padding: '3px 10px',
                borderRadius: 'var(--radius-pill)',
                background: 'var(--color-surface-alt)',
                color: 'var(--color-text)',
                fontSize: 'var(--text-meta)',
                fontWeight: 600,
              }}
            >
              {LANGUAGE_LABELS[book.language]}
            </span>
            <span
              style={{
                padding: '3px 10px',
                borderRadius: 'var(--radius-pill)',
                background: 'var(--color-surface-alt)',
                color: 'var(--color-muted)',
                fontSize: 'var(--text-meta)',
                fontWeight: 600,
              }}
            >
              {book.publishedChapterCount} chương công bố
            </span>
          </div>

          <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
            {book.categories.map((cat) => (
              <Link
                key={cat.id}
                href={`/books?category=${encodeURIComponent(cat.slug)}`}
                style={{
                  padding: '4px 10px',
                  borderRadius: 'var(--radius-sm)',
                  background: 'var(--color-surface-alt)',
                  border: '1px solid var(--color-border-subtle)',
                  color: 'var(--color-text)',
                  fontSize: 'var(--text-meta)',
                  textDecoration: 'none',
                }}
              >
                {cat.name}
              </Link>
            ))}
          </div>

          <p style={{ margin: 0, lineHeight: 1.75, whiteSpace: 'pre-wrap' }}>{book.description}</p>

          {(book.sourceNote || book.licenseInfo) && (
            <div
              style={{
                display: 'flex',
                alignItems: 'flex-start',
                gap: '8px',
                padding: 'var(--space-3)',
                borderRadius: 'var(--radius-md)',
                background: 'var(--color-surface-alt)',
                fontSize: 'var(--text-small)',
                color: 'var(--color-muted)',
              }}
            >
              <Info size={16} aria-hidden="true" style={{ flexShrink: 0, marginTop: '2px' }} />
              <div>
                {book.sourceNote && (
                  <div>
                    <strong>Nguồn:</strong> {book.sourceNote}
                  </div>
                )}
                {book.licenseInfo && (
                  <div>
                    <strong>Giấy phép:</strong> {book.licenseInfo}
                  </div>
                )}
              </div>
            </div>
          )}

          {/* Primary Read Action (Reader bookmark & resume added in Slice 08) */}
          <div style={{ display: 'flex', gap: 'var(--space-3)', flexWrap: 'wrap', marginTop: 'var(--space-2)' }}>
            {book.firstChapterSlug && (
              <Link
                href={`/books/${encodeURIComponent(book.slug)}/chapters/${encodeURIComponent(book.firstChapterSlug)}`}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '8px',
                  minHeight: 'var(--touch-target)',
                  padding: '10px 20px',
                  borderRadius: 'var(--radius-md)',
                  background: 'var(--color-primary)',
                  color: 'var(--color-on-primary)',
                  fontWeight: 600,
                  textDecoration: 'none',
                }}
              >
                <BookOpen size={18} aria-hidden="true" />
                <span>{copy.ui_copy.cta.read_from_start}</span>
              </Link>
            )}
          </div>
        </div>
      </section>

      {/* Table of Contents (50 chapters/page) */}
      <section
        id="toc"
        style={{
          background: 'var(--color-surface)',
          border: '1px solid var(--color-border-subtle)',
          borderRadius: 'var(--radius-lg)',
          padding: 'var(--space-5)',
          boxShadow: 'var(--shadow-sm)',
        }}
      >
        <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: 'var(--space-4)' }}>
          <FileText size={20} aria-hidden="true" />
          <span>Mục lục ({book.publishedChapterCount} chương)</span>
        </h2>

        {chapters.length === 0 ? (
          <p style={{ color: 'var(--color-muted)', margin: 0 }}>Chưa có chương công bố nào.</p>
        ) : (
          <ol
            style={{
              listStyle: 'none',
              margin: 0,
              padding: 0,
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))',
              gap: 'var(--space-2)',
            }}
          >
            {chapters.map((ch) => (
              <li key={ch.id}>
                <Link
                  href={`/books/${encodeURIComponent(book.slug)}/chapters/${encodeURIComponent(ch.chapterSlug)}`}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '10px',
                    minHeight: 'var(--touch-target)',
                    padding: '10px 12px',
                    borderRadius: 'var(--radius-md)',
                    border: '1px solid var(--color-border-subtle)',
                    background: 'var(--color-bg)',
                    color: 'var(--color-text)',
                    textDecoration: 'none',
                    fontSize: 'var(--text-small)',
                  }}
                >
                  <span style={{ fontWeight: 700, color: 'var(--color-primary)', whiteSpace: 'nowrap' }}>
                    Ch. {ch.chapterNumber}
                  </span>
                  <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                    {ch.title}
                  </span>
                </Link>
              </li>
            ))}
          </ol>
        )}

        {tocPagination && tocPagination.totalPages > 1 && (
          <nav
            aria-label="Phân trang mục lục"
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: 'var(--space-3)',
              flexWrap: 'wrap',
              marginTop: 'var(--space-5)',
              paddingTop: 'var(--space-4)',
              borderTop: '1px solid var(--color-border-subtle)',
            }}
          >
            <span style={{ fontSize: 'var(--text-small)', color: 'var(--color-muted)' }}>
              Trang mục lục <strong>{tocPagination.page}</strong> / {tocPagination.totalPages}
            </span>
            <div style={{ display: 'flex', gap: 'var(--space-2)' }}>
              {tocPagination.hasPreviousPage && (
                <Link
                  href={`/books/${encodeURIComponent(book.slug)}?page=${tocPagination.page - 1}#toc`}
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '6px',
                    minHeight: 'var(--touch-target)',
                    padding: '8px 14px',
                    borderRadius: 'var(--radius-md)',
                    border: '1px solid var(--color-border)',
                    color: 'var(--color-text)',
                    textDecoration: 'none',
                  }}
                >
                  <ChevronLeft size={16} aria-hidden="true" />
                  <span>Trang trước</span>
                </Link>
              )}
              {tocPagination.hasNextPage && (
                <Link
                  href={`/books/${encodeURIComponent(book.slug)}?page=${tocPagination.page + 1}#toc`}
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '6px',
                    minHeight: 'var(--touch-target)',
                    padding: '8px 14px',
                    borderRadius: 'var(--radius-md)',
                    border: '1px solid var(--color-border)',
                    color: 'var(--color-text)',
                    textDecoration: 'none',
                  }}
                >
                  <span>Trang sau</span>
                  <ChevronRight size={16} aria-hidden="true" />
                </Link>
              )}
            </div>
          </nav>
        )}
      </section>
    </PublicShell>
  );
}
