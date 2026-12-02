import { ArrowRight, BookOpen, FolderTree, Search, Sparkles } from 'lucide-react';
import Link from 'next/link';
import copy from '@/content/pages-and-copy.json';
import { BookCard } from '@/components/BookCard';
import cardStyles from '@/components/BookCard.module.css';
import { PublicShell } from '@/components/PublicShell';
import type { PublicCategoryDto } from '@/lib/category-client';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import { fetchBackendServer } from '@/lib/server-api';

export const dynamic = 'force-dynamic';

export default async function HomePage() {
  const [featuredRes, latestRes, categoriesRes] = await Promise.all([
    fetchBackendServer<PublicBookSummaryDto[]>('/api/v1/books?sort=featured&page=1&pageSize=4'),
    fetchBackendServer<PublicBookSummaryDto[]>('/api/v1/books?sort=latest&page=1&pageSize=8'),
    fetchBackendServer<PublicCategoryDto[]>('/api/v1/categories'),
  ]);

  const featuredBooks = featuredRes.ok ? featuredRes.data : [];
  const latestBooks = latestRes.ok ? latestRes.data : [];
  const categories = categoriesRes.ok ? categoriesRes.data : [];
  const backendUnavailable = !featuredRes.ok && !latestRes.ok && !categoriesRes.ok;

  return (
    <PublicShell>
      {/* Hero Banner */}
      <section
        style={{
          background: 'var(--color-surface)',
          border: '1px solid var(--color-border-subtle)',
          borderLeft: '4px solid var(--color-primary)',
          borderRadius: 'var(--radius-lg)',
          padding: 'var(--space-6)',
          boxShadow: 'var(--shadow-sm)',
          marginBottom: 'var(--space-7)',
        }}
      >
        <p
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '6px',
            margin: '0 0 var(--space-2)',
            fontSize: 'var(--text-meta)',
            fontWeight: 700,
            textTransform: 'uppercase',
            letterSpacing: '0.08em',
            color: 'var(--color-primary)',
          }}
        >
          <Sparkles size={14} aria-hidden="true" />
          <span>Thư viện đọc sách phi thương mại</span>
        </p>
        <h1 style={{ marginBottom: 'var(--space-3)' }}>{copy.seo_templates.home.title}</h1>
        <p style={{ color: 'var(--color-muted)', maxWidth: '680px', marginBottom: 'var(--space-5)' }}>
          {copy.seo_templates.home.description}
        </p>

        <form
          action="/books"
          method="GET"
          role="search"
          style={{ display: 'flex', gap: 'var(--space-2)', flexWrap: 'wrap', maxWidth: '560px', marginBottom: 'var(--space-4)' }}
        >
          <label htmlFor="hero-search" className="sr-only">
            Tìm theo tên sách hoặc tác giả
          </label>
          <input
            id="hero-search"
            name="q"
            type="search"
            placeholder="Tìm tên sách hoặc tên tác giả (không cần dấu)…"
            style={{
              flex: '1 1 240px',
              minHeight: 'var(--touch-target)',
              padding: '10px 14px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--color-border)',
              background: 'var(--color-bg)',
              color: 'var(--color-text)',
              fontFamily: 'inherit',
              fontSize: 'var(--text-body)',
            }}
          />
          <button
            type="submit"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              minHeight: 'var(--touch-target)',
              padding: '10px 18px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--color-primary)',
              background: 'var(--color-primary)',
              color: 'var(--color-on-primary)',
              fontFamily: 'inherit',
              fontSize: 'var(--text-button)',
              fontWeight: 600,
              cursor: 'pointer',
            }}
          >
            <Search size={16} aria-hidden="true" />
            <span>Tìm sách</span>
          </button>
        </form>

        <div style={{ display: 'flex', gap: 'var(--space-3)', flexWrap: 'wrap', fontSize: 'var(--text-small)' }}>
          <Link href="/books" style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', fontWeight: 600 }}>
            <BookOpen size={15} aria-hidden="true" />
            <span>Khám phá toàn bộ kho sách</span>
            <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </div>
      </section>

      {backendUnavailable && (
        <div
          role="alert"
          style={{
            padding: 'var(--space-4)',
            borderRadius: 'var(--radius-md)',
            background: 'var(--color-danger-bg)',
            color: 'var(--color-danger)',
            border: '1px solid var(--color-danger)',
            marginBottom: 'var(--space-6)',
          }}
        >
          {copy.ui_copy.exceptions['EX-21']}
        </div>
      )}

      {/* Featured Books */}
      {featuredBooks.length > 0 && (
        <section style={{ marginBottom: 'var(--space-7)' }}>
          <div style={{ display: 'flex', alignItems: 'baseline', justifyContent: 'space-between', gap: '12px', marginBottom: 'var(--space-4)', flexWrap: 'wrap' }}>
            <h2 style={{ margin: 0 }}>Sách nổi bật</h2>
            <Link href="/books?sort=featured" style={{ fontSize: 'var(--text-small)', fontWeight: 600 }}>
              Xem tất cả →
            </Link>
          </div>
          <div className={cardStyles.grid}>
            {featuredBooks.map((book) => (
              <BookCard key={book.id} book={book} />
            ))}
          </div>
        </section>
      )}

      {/* Latest Updated Books */}
      <section style={{ marginBottom: 'var(--space-7)' }}>
        <div style={{ display: 'flex', alignItems: 'baseline', justifyContent: 'space-between', gap: '12px', marginBottom: 'var(--space-4)', flexWrap: 'wrap' }}>
          <h2 style={{ margin: 0 }}>Mới cập nhật</h2>
          <Link href="/books?sort=latest" style={{ fontSize: 'var(--text-small)', fontWeight: 600 }}>
            Xem kho sách →
          </Link>
        </div>

        {latestBooks.length > 0 ? (
          <div className={cardStyles.grid}>
            {latestBooks.map((book) => (
              <BookCard key={book.id} book={book} />
            ))}
          </div>
        ) : (
          !backendUnavailable && (
            <p style={{ color: 'var(--color-muted)' }}>Chưa có tác phẩm nào được công bố trong thư viện.</p>
          )
        )}
      </section>

      {/* Explore Categories */}
      {categories.length > 0 && (
        <section id="categories" style={{ marginBottom: 'var(--space-7)' }}>
          <h2 style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: 'var(--space-4)' }}>
            <FolderTree size={22} aria-hidden="true" />
            <span>Khám phá thể loại</span>
          </h2>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 'var(--space-2)' }}>
            {categories.map((cat) => (
              <Link
                key={cat.id}
                href={`/books?category=${encodeURIComponent(cat.slug)}`}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '8px',
                  minHeight: 'var(--touch-target)',
                  padding: '8px 14px',
                  borderRadius: 'var(--radius-pill)',
                  background: 'var(--color-surface)',
                  border: '1px solid var(--color-border-subtle)',
                  color: 'var(--color-text)',
                  fontSize: 'var(--text-small)',
                  fontWeight: 500,
                  textDecoration: 'none',
                }}
              >
                <span>{cat.name}</span>
                <span
                  style={{
                    fontSize: 'var(--text-meta)',
                    fontWeight: 700,
                    padding: '1px 7px',
                    borderRadius: 'var(--radius-pill)',
                    background: 'var(--color-surface-alt)',
                    color: 'var(--color-muted)',
                  }}
                >
                  {cat.publishedBookCount}
                </span>
              </Link>
            ))}
          </div>
        </section>
      )}
    </PublicShell>
  );
}
