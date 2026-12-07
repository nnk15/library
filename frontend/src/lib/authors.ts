import authorsData from '../content/authors.json' with { type: 'json' };
import type { BookLanguage } from './book-schemas.ts';
import type { PublicBookSummaryDto } from './public-types.ts';

export interface CuratedAuthorProfile {
  slug: string;
  name: string;
  lifespan: string;
  nationality: string;
  language: BookLanguage;
  eraOrStyle: string;
  bio: string;
  portraitUrl: string | null;
  notableWorks: string[];
}

export interface AuthorDirectoryItem extends CuratedAuthorProfile {
  bookCount: number;
  totalChapterCount: number;
}

export interface AuthorPageData {
  profile: CuratedAuthorProfile;
  books: PublicBookSummaryDto[];
  totalChapterCount: number;
}

const CURATED_AUTHORS: CuratedAuthorProfile[] = authorsData as CuratedAuthorProfile[];

const CURATED_BY_SLUG = new Map<string, CuratedAuthorProfile>(
  CURATED_AUTHORS.map((author) => [author.slug, author]),
);

/**
 * Deterministic URL slug generator for author names (Vietnamese-aware).
 */
export function slugifyAuthorName(name: string): string {
  const normalized = name
    .normalize('NFKD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'd')
    .replace(/ð/g, 'd')
    .replace(/Ð/g, 'd')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');

  return normalized || 'khuyet-danh';
}

/**
 * Extracts 1–2 uppercase initials for the fallback portrait monogram.
 */
export function getAuthorInitials(name: string): string {
  const tokens = name
    .trim()
    .split(/\s+/)
    .filter((t) => /[A-Za-zÀ-ỹ0-9]/.test(t));

  if (tokens.length === 0) return '?';
  if (tokens.length === 1) return tokens[0].slice(0, 2).toUpperCase();
  const first = tokens[0].charAt(0);
  const last = tokens[tokens.length - 1].charAt(0);
  return `${first}${last}`.toUpperCase();
}

export function getAllCuratedAuthors(): CuratedAuthorProfile[] {
  return CURATED_AUTHORS;
}

export function findCuratedAuthorBySlug(slug: string): CuratedAuthorProfile | null {
  return CURATED_BY_SLUG.get(slug.trim().toLowerCase()) ?? null;
}

export function findCuratedAuthorByName(name: string): CuratedAuthorProfile | null {
  return findCuratedAuthorBySlug(slugifyAuthorName(name));
}

function buildFallbackProfile(name: string, slug: string, language: BookLanguage): CuratedAuthorProfile {
  const displayName = name.trim() || 'Khuyết danh';
  return {
    slug,
    name: displayName,
    lifespan: language === 'vi' ? 'Văn học Việt Nam' : 'Văn học Thế giới',
    nationality: language === 'vi' ? 'Việt Nam' : 'Quốc tế',
    language,
    eraOrStyle: 'Tác giả trên Library',
    bio: `${displayName} là tác giả có tác phẩm đang được lưu trữ và phục vụ đọc trực tuyến miễn phí trên Library. Mời bạn khám phá danh sách các tác phẩm của ${displayName} ngay bên dưới.`,
    portraitUrl: null,
    notableWorks: [],
  };
}

/**
 * Groups live published books into a sorted directory of authors enriched with portraits & bios.
 * Supports newly added authors dynamically even if they are not yet in authors.json.
 */
export function buildAuthorDirectory(books: PublicBookSummaryDto[]): AuthorDirectoryItem[] {
  const grouped = new Map<
    string,
    {
      displayName: string;
      language: BookLanguage;
      bookCount: number;
      totalChapterCount: number;
    }
  >();

  for (const book of books) {
    const rawName = book.authorName?.trim() || 'Khuyết danh';
    const slug = slugifyAuthorName(rawName);
    const existing = grouped.get(slug);
    if (existing) {
      existing.bookCount += 1;
      existing.totalChapterCount += book.publishedChapterCount || 0;
    } else {
      grouped.set(slug, {
        displayName: rawName,
        language: book.language,
        bookCount: 1,
        totalChapterCount: book.publishedChapterCount || 0,
      });
    }
  }

  const items: AuthorDirectoryItem[] = [];
  for (const [slug, stats] of grouped.entries()) {
    const curated = CURATED_BY_SLUG.get(slug);
    const profile = curated ?? buildFallbackProfile(stats.displayName, slug, stats.language);
    items.push({
      ...profile,
      bookCount: stats.bookCount,
      totalChapterCount: stats.totalChapterCount,
    });
  }

  // Sort: Vietnamese authors first, then highest bookCount, then alphabetically (Vietnamese locale)
  items.sort((a, b) => {
    if (a.language !== b.language) {
      return a.language === 'vi' ? -1 : 1;
    }
    if (a.slug === 'khuyet-danh' && b.slug !== 'khuyet-danh') return 1;
    if (b.slug === 'khuyet-danh' && a.slug !== 'khuyet-danh') return -1;
    if (b.bookCount !== a.bookCount) {
      return b.bookCount - a.bookCount;
    }
    return a.name.localeCompare(b.name, 'vi');
  });

  return items;
}

/**
 * Selects up to `limit` diverse spotlight authors for the homepage.
 * Starts from authors present in `sampleBooks` (excluding anonymous entries when named authors exist)
 * and backfills from curated authors with portraits so bulk additions by one author never collapse
 * the homepage showcase to a single person.
 */
export function selectSpotlightAuthors(
  sampleBooks: PublicBookSummaryDto[],
  limit = 6,
): CuratedAuthorProfile[] {
  if (sampleBooks.length === 0 || limit <= 0) return [];

  const fromSample = buildAuthorDirectory(sampleBooks).filter((a) => a.slug !== 'khuyet-danh');
  const selected: CuratedAuthorProfile[] = [];
  const seen = new Set<string>();

  for (const author of fromSample) {
    if (selected.length >= limit) break;
    seen.add(author.slug);
    selected.push(author);
  }

  if (selected.length < limit) {
    const curatedPool = [
      ...CURATED_AUTHORS.filter((a) => a.language === 'vi' && a.slug !== 'khuyet-danh' && a.portraitUrl),
      ...CURATED_AUTHORS.filter((a) => a.language === 'en' && a.portraitUrl),
      ...CURATED_AUTHORS.filter((a) => a.slug !== 'khuyet-danh' && !a.portraitUrl),
    ];
    for (const author of curatedPool) {
      if (selected.length >= limit) break;
      if (!seen.has(author.slug)) {
        seen.add(author.slug);
        selected.push(author);
      }
    }
  }

  return selected;
}

/**
 * Resolves full profile + exact book list for `/authors/[authorSlug]`.
 * Returns `null` when neither curated data nor any published book matches the slug.
 */
export function resolveAuthorPageData(
  authorSlug: string,
  allBooks: PublicBookSummaryDto[],
): AuthorPageData | null {
  const normalizedSlug = authorSlug.trim().toLowerCase();
  if (!normalizedSlug) return null;

  const matchingBooks = allBooks.filter(
    (book) => slugifyAuthorName(book.authorName || 'Khuyết danh') === normalizedSlug,
  );

  const curated = CURATED_BY_SLUG.get(normalizedSlug);
  if (!curated && matchingBooks.length === 0) {
    return null;
  }

  const profile =
    curated ??
    buildFallbackProfile(
      matchingBooks[0].authorName || 'Khuyết danh',
      normalizedSlug,
      matchingBooks[0].language,
    );

  const sortedBooks = [...matchingBooks].sort((a, b) => a.title.localeCompare(b.title, 'vi'));
  const totalChapterCount = sortedBooks.reduce((sum, b) => sum + (b.publishedChapterCount || 0), 0);

  return {
    profile,
    books: sortedBooks,
    totalChapterCount,
  };
}
