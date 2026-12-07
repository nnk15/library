import { BookOpen, ChevronLeft, ChevronRight, RotateCcw, Search } from 'lucide-react';
import type { Metadata } from 'next';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import copy from '@/content/pages-and-copy.json';
import { BookCard } from '@/components/BookCard';
import cardStyles from '@/components/BookCard.module.css';
import { PublicShell } from '@/components/PublicShell';
import type { PublicCategoryDto } from '@/lib/category-client';
import { CATALOG_SORTS, catalogSort } from '@/lib/catalog-search';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import { fetchBackendServer } from '@/lib/server-api';

export const dynamic = 'force-dynamic';

type RawSearchParams = Record<string, string | string[] | undefined>;

function pickFirst(val: string | string[] | undefined): string {
  if (Array.isArray(val)) return (val[0] ?? '').trim();
  return (val ?? '').trim();
}

function buildCatalogUrl(params: { q?: string; category?: string; sort?: string; page?: number }): string {
  const qs = new URLSearchParams();
  if (params.q) qs.set('q', params.q);
  if (params.category) qs.set('category', params.category);
  if (params.sort && params.sort !== 'latest') qs.set('sort', params.sort);
  if (params.page && params.page > 1) qs.set('page', String(params.page));
  const query = qs.toString();
  return query ? `/books?${query}` : '/books';
}

export async function generateMetadata({
  searchParams,
}: {
  searchParams: Promise<RawSearchParams>;
}): Promise<Metadata> {
  const sp = await searchParams;
  const q = pickFirst(sp.q);
  const category = pickFirst(sp.category).toLowerCase();
  const sort = pickFirst(sp.sort).toLowerCase();
  const pageRaw = pickFirst(sp.page);
  const page = pageRaw ? Number(pageRaw) : 1;

  const isFiltered = Boolean(q || category || (sort && sort !== 'latest'));
  const canonical = buildCatalogUrl({
    q: q || undefined,
    category: category || undefined,
    sort: sort || undefined,
    page: Number.isInteger(page) && page > 1 ? page : undefined,
  });

  let title = copy.seo_templates.catalog.title;
  let description = copy.seo_templates.catalog.description;
  if (category) {
    const catsRes = await fetchBackendServer<PublicCategoryDto[]>('/api/v1/categories');
    const matched = catsRes.ok ? catsRes.data.find((c) => c.slug === category) : undefined;
    if (matched) {
      title = copy.seo_templates.category.title.replace('{categoryName}', matched.name);
      description = copy.seo_templates.category.description.replace('{categoryName}', matched.name);
    }
  }

  return {
    title,
    description,
    alternates: { canonical },
    robots: isFiltered ? { index: false, follow: true } : { index: true, follow: true },
  };
}

export default async function BooksCatalogPage({
  searchParams,
}: {
  searchParams: Promise<RawSearchParams>;
}) {
  const sp = await searchParams;
  const q = pickFirst(sp.q);
  const category = pickFirst(sp.category).toLowerCase();
  const sort = catalogSort(pickFirst(sp.sort).toLowerCase());
  const pageRaw = pickFirst(sp.page);
  const page = pageRaw ? Number(pageRaw) : 1;

  if (!Number.isInteger(page) || page < 1 || page > 10_000) {
    notFound();
  }

  const backendQs = new URLSearchParams();
  if (q) backendQs.set('q', q);
  if (category) backendQs.set('category', category);
  backendQs.set('sort', sort);
  backendQs.set('page', String(page));
  backendQs.set('pageSize', '12');

  const [booksRes, categoriesRes] = await Promise.all([
    fetchBackendServer<PublicBookSummaryDto[]>(`/api/v1/books?${backendQs.toString()}`),
    fetchBackendServer<PublicCategoryDto[]>('/api/v1/categories'),
  ]);

  // §2.3.3: Out-of-range page returns real HTTP 404 before streaming
  if (!booksRes.ok && booksRes.status === 404 && booksRes.code === 'PAGE_NOT_FOUND') {
    notFound();
  }

  const invalidCategoryFilter =
    !booksRes.ok && booksRes.status === 404 && booksRes.code === 'CATEGORY_NOT_FOUND';
  const categories = categoriesRes.ok ? categoriesRes.data : [];
  const books = booksRes.ok ? booksRes.data : [];
  const pagination = booksRes.ok ? booksRes.pagination : undefined;
  const activeCategory = categories.find((c) => c.slug === category);
  const hasFilters = Boolean(q || category || sort !== 'latest');

  return (
    <PublicShell>
      <div style={{ marginBottom: 'var(--space-5)' }}>
        <nav aria-label="Breadcrumb" style={{ fontSize: 'var(--text-small)', color: 'var(--color-muted)', marginBottom: 'var(--space-2)' }}>
          <Link href="/">Trang chủ</Link>
          <span aria-hidden="true"> / </span>
          <span>Kho sách</span>
        </nav>
        <h1>{activeCategory ? `Thể loại: ${activeCategory.name}` : sort === 'featured' ? 'Sách nổi bật' : 'Kho sách trực tuyến'}</h1>
        <p style={{ color: 'var(--color-muted)', margin: 0 }}>
          Tìm kiếm không phân biệt dấu theo tên sách hoặc tác giả, kết hợp lọc theo thể loại văn học.
        </p>
      </div>

      {/* Filter & Search Bar */}
      <form
        action="/books"
        method="GET"
        role="search"
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
          gap: 'var(--space-3)',
          background: 'var(--color-surface)',
          border: '1px solid var(--color-border-subtle)',
          borderRadius: 'var(--radius-lg)',
          padding: 'var(--space-4)',
          marginBottom: 'var(--space-5)',
        }}
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
          <label htmlFor="catalog-q" style={{ fontSize: 'var(--text-meta)', fontWeight: 600, color: 'var(--color-muted)' }}>
            Từ khóa
          </label>
          <input
            id="catalog-q"
            name="q"
            type="search"
            defaultValue={q}
            placeholder="Tên sách hoặc tác giả…"
            style={{
              minHeight: 'var(--touch-target)',
              padding: '8px 12px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--color-border)',
              background: 'var(--color-bg)',
              color: 'var(--color-text)',
              fontFamily: 'inherit',
            }}
          />
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
          <label htmlFor="catalog-category" style={{ fontSize: 'var(--text-meta)', fontWeight: 600, color: 'var(--color-muted)' }}>
            Thể loại
          </label>
          <select
            id="catalog-category"
            name="category"
            defaultValue={category}
            style={{
              minHeight: 'var(--touch-target)',
              padding: '8px 12px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--color-border)',
              background: 'var(--color-bg)',
              color: 'var(--color-text)',
              fontFamily: 'inherit',
            }}
          >
            <option value="">Tất cả thể loại</option>
            {categories.map((c) => (
              <option key={c.id} value={c.slug}>
                {c.name} ({c.publishedBookCount})
              </option>
            ))}
          </select>
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
          <label htmlFor="catalog-sort" style={{ fontSize: 'var(--text-meta)', fontWeight: 600, color: 'var(--color-muted)' }}>
            Sắp xếp
          </label>
          <select
            id="catalog-sort"
            name="sort"
            defaultValue={sort}
            style={{
              minHeight: 'var(--touch-target)',
              padding: '8px 12px',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--color-border)',
              background: 'var(--color-bg)',
              color: 'var(--color-text)',
              fontFamily: 'inherit',
            }}
          >
            {Object.entries(CATALOG_SORTS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
        </div>

        <div style={{ display: 'flex', alignItems: 'flex-end', gap: '8px', flexWrap: 'wrap' }}>
          <button
            type="submit"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              minHeight: 'var(--touch-target)',
              padding: '8px 16px',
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
            <span>Áp dụng</span>
          </button>

          {hasFilters && (
            <Link
              href="/books"
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '6px',
                minHeight: 'var(--touch-target)',
                padding: '8px 14px',
                borderRadius: 'var(--radius-md)',
                border: '1px solid var(--color-border)',
                background: 'var(--color-surface)',
                color: 'var(--color-text)',
                fontSize: 'var(--text-button)',
                textDecoration: 'none',
              }}
            >
              <RotateCcw size={15} aria-hidden="true" />
              <span>Đặt lại</span>
            </Link>
          )}
        </div>
      </form>

      {invalidCategoryFilter ? (
        <div
          role="alert"
          style={{
            background: 'var(--color-surface)',
            border: '1px solid var(--color-border-subtle)',
            borderRadius: 'var(--radius-lg)',
            padding: 'var(--space-6)',
            textAlign: 'center',
          }}
        >
          <p style={{ marginBottom: 'var(--space-4)', color: 'var(--color-muted)' }}>
            Thể loại lọc &ldquo;{category}&rdquo; không tồn tại trong hệ thống.
          </p>
          <Link href="/books" style={{ fontWeight: 600 }}>
            ← Quay lại toàn bộ kho sách
          </Link>
        </div>
      ) : !booksRes.ok ? (
        <div
          role="alert"
          style={{
            padding: 'var(--space-4)',
            borderRadius: 'var(--radius-md)',
            background: 'var(--color-danger-bg)',
            color: 'var(--color-danger)',
            border: '1px solid var(--color-danger)',
          }}
        >
          {booksRes.message}
        </div>
      ) : books.length === 0 ? (
        <div
          style={{
            background: 'var(--color-surface)',
            border: '1px solid var(--color-border-subtle)',
            borderRadius: 'var(--radius-lg)',
            padding: 'var(--space-6)',
            textAlign: 'center',
          }}
        >
          <BookOpen size={32} style={{ color: 'var(--color-muted)', marginBottom: '8px' }} aria-hidden="true" />
          <p style={{ marginBottom: 'var(--space-4)', color: 'var(--color-muted)' }}>
            {copy.ui_copy.exceptions['EX-01']}
          </p>
          {hasFilters && (
            <Link href="/books" style={{ fontWeight: 600 }}>
              {copy.ui_copy.cta.reset_filter}
            </Link>
          )}
        </div>
      ) : (
        <>
          {pagination && (
            <p style={{ color: 'var(--color-muted)', fontSize: 'var(--text-small)', marginBottom: 'var(--space-4)' }}>
              Hiển thị <strong>{books.length}</strong> / <strong>{pagination.totalItems}</strong> tác phẩm
            </p>
          )}

          <div className={cardStyles.grid}>
            {books.map((book) => (
              <BookCard key={book.id} book={book} />
            ))}
          </div>

          {pagination && pagination.totalPages > 1 && (
            <nav
              aria-label="Phân trang kho sách"
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 'var(--space-3)',
                flexWrap: 'wrap',
                marginTop: 'var(--space-6)',
                paddingTop: 'var(--space-4)',
                borderTop: '1px solid var(--color-border-subtle)',
              }}
            >
              <span style={{ fontSize: 'var(--text-small)', color: 'var(--color-muted)' }}>
                Trang <strong>{pagination.page}</strong> / {pagination.totalPages}
              </span>
              <div style={{ display: 'flex', gap: 'var(--space-2)' }}>
                {pagination.hasPreviousPage && (
                  <Link
                    href={buildCatalogUrl({ q, category, sort, page: pagination.page - 1 })}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '6px',
                      minHeight: 'var(--touch-target)',
                      padding: '8px 14px',
                      borderRadius: 'var(--radius-md)',
                      border: '1px solid var(--color-border)',
                      background: 'var(--color-surface)',
                      color: 'var(--color-text)',
                      textDecoration: 'none',
                    }}
                  >
                    <ChevronLeft size={16} aria-hidden="true" />
                    <span>Trang trước</span>
                  </Link>
                )}
                {pagination.hasNextPage && (
                  <Link
                    href={buildCatalogUrl({ q, category, sort, page: pagination.page + 1 })}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '6px',
                      minHeight: 'var(--touch-target)',
                      padding: '8px 14px',
                      borderRadius: 'var(--radius-md)',
                      border: '1px solid var(--color-border)',
                      background: 'var(--color-surface)',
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
        </>
      )}
    </PublicShell>
  );
}
