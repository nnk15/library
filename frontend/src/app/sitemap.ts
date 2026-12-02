import type { MetadataRoute } from 'next';
import { fetchBackendServer } from '@/lib/server-api';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import { buildSitemapEntries } from '@/lib/sitemap-builder';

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

  return buildSitemapEntries(origin, async (page, pageSize) => {
    const res = await fetchBackendServer<PublicBookSummaryDto[]>(
      `/api/v1/books?sort=latest&page=${page}&pageSize=${pageSize}`,
      10_000,
    );
    if (!res.ok) {
      return {
        ok: false,
        status: res.status,
        code: res.code,
        message: res.message,
      };
    }
    return {
      ok: true,
      data: res.data.map((b) => ({ slug: b.slug, latestChapterAt: b.latestChapterAt })),
      hasNextPage: Boolean(res.pagination?.hasNextPage),
    };
  });
}
