import { ArrowLeft, BookOpen, Calendar, Globe2, Sparkles } from 'lucide-react';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { AuthorPortrait } from '@/components/AuthorPortrait';
import { BookCard } from '@/components/BookCard';
import { PublicShell } from '@/components/PublicShell';
import { findCuratedAuthorBySlug, resolveAuthorPageData } from '@/lib/authors';
import { fetchAllPublishedBooksServer } from '@/lib/authors-server';
import styles from './AuthorDetail.module.css';

export const dynamic = 'force-dynamic';

function truncateMeta(text: string, maxLen = 155): string {
  const clean = text.replace(/\s+/g, ' ').trim();
  if (clean.length <= maxLen) return clean;
  return `${clean.slice(0, maxLen - 1).trimEnd()}…`;
}

export async function generateMetadata({
  params,
}: {
  params: Promise<{ authorSlug: string }>;
}): Promise<Metadata> {
  const { authorSlug } = await params;
  const curated = findCuratedAuthorBySlug(authorSlug);
  if (curated) {
    return {
      title: `${curated.name} — Tiểu sử & Tác phẩm | Library`,
      description: truncateMeta(curated.bio, 155),
      alternates: { canonical: `/authors/${encodeURIComponent(curated.slug)}` },
      openGraph: curated.portraitUrl
        ? {
            title: `${curated.name} | Library`,
            description: truncateMeta(curated.bio, 155),
            images: [{ url: curated.portraitUrl, alt: `Chân dung tác giả ${curated.name}` }],
          }
        : undefined,
    };
  }

  const booksRes = await fetchAllPublishedBooksServer();
  if (!booksRes.ok) {
    return {
      title: 'Tác giả | Library',
      robots: { index: false, follow: false },
    };
  }
  const resolved = resolveAuthorPageData(authorSlug, booksRes.data);
  if (!resolved) {
    return {
      title: 'Không tìm thấy tác giả | Library',
      robots: { index: false, follow: false },
    };
  }

  return {
    title: `${resolved.profile.name} — Tiểu sử & Tác phẩm | Library`,
    description: truncateMeta(resolved.profile.bio, 155),
    alternates: { canonical: `/authors/${encodeURIComponent(resolved.profile.slug)}` },
  };
}

export default async function AuthorDetailPage({
  params,
}: {
  params: Promise<{ authorSlug: string }>;
}) {
  const { authorSlug } = await params;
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

  const data = resolveAuthorPageData(authorSlug, booksRes.data);
  if (!data) {
    notFound();
  }

  const { profile, books, totalChapterCount } = data;

  return (
    <PublicShell>
      <nav aria-label="Breadcrumb" className={styles.breadcrumb}>
        <Link href="/">Trang chủ</Link>
        <span aria-hidden="true"> / </span>
        <Link href="/authors">Tác giả</Link>
        <span aria-hidden="true"> / </span>
        <span>{profile.name}</span>
      </nav>

      {/* Author Introduction Hero Card */}
      <section className={styles.heroCard} aria-labelledby="author-name-heading">
        <div className={styles.portraitCol}>
          <AuthorPortrait
            name={profile.name}
            portraitUrl={profile.portraitUrl}
            variant="hero"
          />
        </div>

        <div className={styles.infoCol}>
          <div className={styles.eyebrow}>HỒ SƠ TÁC GIẢ</div>
          <h1 id="author-name-heading" className={styles.name}>
            {profile.name}
          </h1>

          <div className={styles.badges}>
            <span className={styles.badge}>
              <Calendar size={14} aria-hidden="true" />
              <span>{profile.lifespan}</span>
            </span>
            <span className={styles.badge}>
              <Globe2 size={14} aria-hidden="true" />
              <span>{profile.nationality}</span>
            </span>
            <span className={styles.badgeAccent}>
              <Sparkles size={14} aria-hidden="true" />
              <span>{profile.eraOrStyle}</span>
            </span>
          </div>

          <p className={styles.bio}>{profile.bio}</p>

          {profile.notableWorks.length > 0 && (
            <div className={styles.notableRow}>
              <span className={styles.notableLabel}>Tác phẩm tiêu biểu:</span>
              <div className={styles.notableChips}>
                {profile.notableWorks.map((work) => (
                  <span key={work} className={styles.notableChip}>
                    {work}
                  </span>
                ))}
              </div>
            </div>
          )}

          <div className={styles.statsRow}>
            <span className={styles.statPill}>
              <BookOpen size={15} aria-hidden="true" />
              <span>
                <strong>{books.length}</strong> tác phẩm trên Library
              </span>
            </span>
            {totalChapterCount > 0 && (
              <span className={styles.statText}>Tổng cộng {totalChapterCount} chương đã công bố</span>
            )}
          </div>
        </div>
      </section>

      {/* Works by this Author */}
      <section className={styles.worksSection} aria-labelledby="author-works-heading">
        <div className={styles.worksHeader}>
          <h2 id="author-works-heading" className={styles.worksTitle}>
            Tác phẩm của {profile.name} ({books.length})
          </h2>
          <Link href="/authors" className={styles.backLink}>
            <ArrowLeft size={15} aria-hidden="true" />
            <span>Tất cả tác giả</span>
          </Link>
        </div>

        {books.length === 0 ? (
          <div className={styles.emptyBox}>
            Hiện chưa có tác phẩm nào của {profile.name} đang được công bố trên thư viện.
          </div>
        ) : (
          <div className={styles.booksGrid}>
            {books.map((book) => (
              <BookCard key={book.id} book={book} />
            ))}
          </div>
        )}
      </section>
    </PublicShell>
  );
}
