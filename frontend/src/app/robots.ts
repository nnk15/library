import type { MetadataRoute } from 'next';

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

export default function robots(): MetadataRoute.Robots {
  const origin = getSiteOrigin();
  return {
    rules: {
      userAgent: '*',
      // Keep /admin/* and /account/* crawlable so search engines read their <meta name="robots" content="noindex">
      // per docs/03-ia-and-user-flow.md §2, and disallow internal API proxy routes.
      allow: '/',
      disallow: '/api/',
    },
    sitemap: `${origin}/sitemap.xml`,
  };
}
