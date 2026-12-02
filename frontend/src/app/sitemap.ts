import type { MetadataRoute } from 'next';
import { fetchBackendServer } from '@/lib/server-api';
import type { PublicBookSummaryDto } from '@/lib/public-types';

export const dynamic = 'force-dynamic';

function getSiteOrigin(): string {
  const raw = process.env.APP_ORIGIN?.trim();
  if (raw) {
    try {
      return new URL(raw).origin;
    } catch {
      // Fallback to localhost when APP_ORIGIN is malformed
    }
  }
  return 'http://localhost:3000';
}

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const origin = getSiteOrigin();

  const staticRoutes: MetadataRoute.Sitemap = [
    { url: `${origin}/`, changeFrequency: 'daily', priority: 1.0 },
    { url: `${origin}/books`, changeFrequency: 'daily', priority: 0.9 },
    { url: `${origin}/about`, changeFrequency: 'monthly', priority: 0.5 },
    { url: `${origin}/terms`, changeFrequency: 'monthly', priority: 0.3 },
    { url: `${origin}/privacy`, changeFrequency: 'monthly', priority: 0.3 },
    { url: `${origin}/credits`, changeFrequency: 'monthly', priority: 0.4 },
  ];

  const bookEntries: MetadataRoute.Sitemap = [];
  const MAX_PAGES = 50;

  for (let page = 1; page <= MAX_PAGES; page += 1) {
    const res = await fetchBackendServer<PublicBookSummaryDto[]>(
      `/api/v1/books?sort=latest&page=${page}`,
      5_000,
    );
    if (!res.ok) {
      break;
    }

    for (const book of res.data) {
      bookEntries.push({
        url: `${origin}/books/${encodeURIComponent(book.slug)}`,
        lastModified: book.latestChapterAt ? new Date(book.latestChapterAt) : undefined,
        changeFrequency: 'weekly',
        priority: 0.8,
      });
    }

    if (!res.pagination?.hasNextPage) {
      break;
    }
  }

  return [...staticRoutes, ...bookEntries];
}
