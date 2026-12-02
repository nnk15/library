export interface SitemapBookItem {
  slug: string;
  latestChapterAt: string | null;
}

export interface SitemapPageResult {
  ok: true;
  data: SitemapBookItem[];
  hasNextPage: boolean;
}

export interface SitemapPageError {
  ok: false;
  status: number;
  code: string;
  message: string;
}

export interface SitemapEntry {
  url: string;
  lastModified?: Date;
  changeFrequency: 'daily' | 'weekly' | 'monthly';
  priority: number;
}

export const SITEMAP_PAGE_SIZE = 24;
export const SITEMAP_MAX_PAGES = 10_000;

/**
 * Builds complete sitemap entries across ALL published books without artificial 50-page truncation.
 * Fails loudly by throwing when the backend returns a non-OK response (e.g., 503) so search engines
 * do NOT receive a misleading HTTP 200 sitemap containing only static pages.
 */
export async function buildSitemapEntries(
  origin: string,
  fetchPage: (page: number, pageSize: number) => Promise<SitemapPageResult | SitemapPageError>,
  maxPages: number = SITEMAP_MAX_PAGES,
): Promise<SitemapEntry[]> {
  const staticRoutes: SitemapEntry[] = [
    { url: `${origin}/`, changeFrequency: 'daily', priority: 1.0 },
    { url: `${origin}/books`, changeFrequency: 'daily', priority: 0.9 },
    { url: `${origin}/about`, changeFrequency: 'monthly', priority: 0.5 },
    { url: `${origin}/terms`, changeFrequency: 'monthly', priority: 0.3 },
    { url: `${origin}/privacy`, changeFrequency: 'monthly', priority: 0.3 },
    { url: `${origin}/credits`, changeFrequency: 'monthly', priority: 0.4 },
  ];

  const bookEntries: SitemapEntry[] = [];
  const seenSlugs = new Set<string>();

  for (let page = 1; page <= maxPages; page += 1) {
    const res = await fetchPage(page, SITEMAP_PAGE_SIZE);
    if (!res.ok) {
      throw new Error(
        `Sitemap backend unavailable on page ${page}: HTTP ${res.status} (${res.code}) - ${res.message}`,
      );
    }

    for (const book of res.data) {
      if (!book.slug || seenSlugs.has(book.slug)) continue;
      seenSlugs.add(book.slug);
      bookEntries.push({
        url: `${origin}/books/${encodeURIComponent(book.slug)}`,
        lastModified: book.latestChapterAt ? new Date(book.latestChapterAt) : undefined,
        changeFrequency: 'weekly',
        priority: 0.8,
      });
    }

    if (!res.hasNextPage || res.data.length === 0) {
      break;
    }
  }

  return [...staticRoutes, ...bookEntries];
}
