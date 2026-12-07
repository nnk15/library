import { getAllCuratedAuthors, slugifyAuthorName } from './authors.ts';
import type { PublicBookSummaryDto } from './public-types.ts';

export const CATALOG_SORTS = {
  latest: 'Mới cập nhật',
  featured: 'Chỉ sách nổi bật',
  views: 'Lượt đọc',
  rating: 'Đánh giá cao nhất',
  chapters: 'Số chương',
} as const;

export function catalogSort(value: string): keyof typeof CATALOG_SORTS {
  return Object.hasOwn(CATALOG_SORTS, value) ? value as keyof typeof CATALOG_SORTS : 'latest';
}

export function searchSuggestions(
  query: string,
  books: Pick<PublicBookSummaryDto, 'slug' | 'title' | 'authorName'>[],
) {
  if (query.trim().length < 2) return [];
  const normalized = slugifyAuthorName(query);
  const authors = new Map<string, string>();
  for (const name of [...books.map(book => book.authorName), ...getAllCuratedAuthors().map(author => author.name)]) {
    const slug = slugifyAuthorName(name);
    if (slug.includes(normalized)) authors.set(slug, name);
  }
  return [
    ...books.slice(0, 6).map(book => ({
      href: '/books/' + encodeURIComponent(book.slug),
      label: book.title,
      detail: book.authorName,
    })),
    ...Array.from(authors).slice(0, 3).map(([slug, name]) => ({
      href: '/authors/' + encodeURIComponent(slug),
      label: name,
      detail: 'Tác giả',
    })),
  ];
}
