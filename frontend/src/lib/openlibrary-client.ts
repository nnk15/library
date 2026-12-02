/**
 * Client-side Open Library Search + Covers API helper.
 * Runs strictly in the browser (Open Library sends Access-Control-Allow-Origin: *)
 * so backend/Next.js servers never fetch arbitrary external URLs (NFR-03).
 */

export interface OpenLibraryCoverCandidate {
  coverId: number;
  title: string;
  authorName: string | null;
  firstPublishYear: number | null;
  previewUrl: string;
  coverUrl: string;
}

export interface SearchOpenLibraryParams {
  title?: string;
  author?: string;
  query?: string;
  limit?: number;
  signal?: AbortSignal;
}

interface OpenLibrarySearchDoc {
  title?: unknown;
  author_name?: unknown;
  cover_i?: unknown;
  first_publish_year?: unknown;
}

interface OpenLibrarySearchResponse {
  docs?: OpenLibrarySearchDoc[];
}

const OPEN_LIBRARY_SEARCH_ENDPOINT = 'https://openlibrary.org/search.json';
const OPEN_LIBRARY_COVERS_BASE = 'https://covers.openlibrary.org/b/id';

export function buildOpenLibraryCoverUrl(
  coverId: number,
  size: 'S' | 'M' | 'L' = 'L',
  options?: { defaultFalse?: boolean },
): string {
  const base = `${OPEN_LIBRARY_COVERS_BASE}/${coverId}-${size}.jpg`;
  return options?.defaultFalse ? `${base}?default=false` : base;
}

export function buildOpenLibrarySearchUrl(params: SearchOpenLibraryParams): string | null {
  const query = params.query?.trim() ?? '';
  const title = params.title?.trim() ?? '';
  const author = params.author?.trim() ?? '';
  const limit = Math.min(Math.max(params.limit ?? 12, 1), 24);

  const search = new URLSearchParams();
  if (query) {
    search.set('q', query);
  } else if (title) {
    search.set('title', title);
    if (author && author.toLowerCase() !== 'khuyết danh') {
      search.set('author', author);
    }
  } else if (author && author.toLowerCase() !== 'khuyết danh') {
    search.set('author', author);
  } else {
    return null;
  }

  search.set('limit', String(limit));
  search.set('fields', 'title,author_name,cover_i,first_publish_year');
  return `${OPEN_LIBRARY_SEARCH_ENDPOINT}?${search.toString()}`;
}

export function parseOpenLibraryCandidates(
  payload: OpenLibrarySearchResponse,
  maxItems = 8,
): OpenLibraryCoverCandidate[] {
  const docs = Array.isArray(payload.docs) ? payload.docs : [];
  const seenCoverIds = new Set<number>();
  const out: OpenLibraryCoverCandidate[] = [];

  for (const doc of docs) {
    if (typeof doc.cover_i !== 'number' || !Number.isInteger(doc.cover_i) || doc.cover_i <= 0) {
      continue;
    }
    if (seenCoverIds.has(doc.cover_i)) {
      continue;
    }
    seenCoverIds.add(doc.cover_i);

    const title = typeof doc.title === 'string' && doc.title.trim() ? doc.title.trim() : 'Không rõ tiêu đề';
    const authorName =
      Array.isArray(doc.author_name) && typeof doc.author_name[0] === 'string' && doc.author_name[0].trim()
        ? doc.author_name[0].trim()
        : null;
    const firstPublishYear =
      typeof doc.first_publish_year === 'number' && Number.isInteger(doc.first_publish_year)
        ? doc.first_publish_year
        : null;

    out.push({
      coverId: doc.cover_i,
      title,
      authorName,
      firstPublishYear,
      previewUrl: buildOpenLibraryCoverUrl(doc.cover_i, 'M', { defaultFalse: true }),
      coverUrl: buildOpenLibraryCoverUrl(doc.cover_i, 'L'),
    });

    if (out.length >= maxItems) {
      break;
    }
  }

  return out;
}

export async function searchOpenLibraryCovers(
  params: SearchOpenLibraryParams,
  fetchImpl: typeof fetch = fetch,
): Promise<OpenLibraryCoverCandidate[]> {
  const url = buildOpenLibrarySearchUrl(params);
  if (!url) {
    return [];
  }

  const res = await fetchImpl(url, {
    method: 'GET',
    headers: { Accept: 'application/json' },
    signal: params.signal,
  });

  if (!res.ok) {
    throw new Error(`Open Library trả về mã lỗi HTTP ${res.status}.`);
  }

  const data = (await res.json()) as OpenLibrarySearchResponse;
  return parseOpenLibraryCandidates(data, 8);
}
