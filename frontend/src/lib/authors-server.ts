import type { PublicBookSummaryDto } from './public-types';
import { fetchBackendServer, type ServerFetchResult } from './server-api';

const CATALOG_PAGE_SIZE = 24;
const MAX_CATALOG_PAGES = 40;

/**
 * Fetches all published books from the backend for author directory / author detail SSR pages.
 * Fetches page 1 first, then fetches remaining pages in parallel so latency stays near 1 round-trip.
 */
export async function fetchAllPublishedBooksServer(): Promise<ServerFetchResult<PublicBookSummaryDto[]>> {
  const firstPage = await fetchBackendServer<PublicBookSummaryDto[]>(
    `/api/v1/books?page=1&pageSize=${CATALOG_PAGE_SIZE}&sort=latest`,
  );

  if (!firstPage.ok) {
    return firstPage;
  }

  const totalPages = Math.min(firstPage.pagination?.totalPages ?? 1, MAX_CATALOG_PAGES);
  if (totalPages <= 1) {
    return firstPage;
  }

  const restPromises: Array<Promise<ServerFetchResult<PublicBookSummaryDto[]>>> = [];
  for (let p = 2; p <= totalPages; p += 1) {
    restPromises.push(
      fetchBackendServer<PublicBookSummaryDto[]>(
        `/api/v1/books?page=${p}&pageSize=${CATALOG_PAGE_SIZE}&sort=latest`,
      ),
    );
  }

  const restResults = await Promise.all(restPromises);
  const allBooks: PublicBookSummaryDto[] = [...firstPage.data];
  const seenIds = new Set(firstPage.data.map((b) => b.id));

  for (const res of restResults) {
    if (!res.ok) {
      return res;
    }
    for (const book of res.data) {
      if (!seenIds.has(book.id)) {
        seenIds.add(book.id);
        allBooks.push(book);
      }
    }
  }

  return {
    ok: true,
    status: 200,
    data: allBooks,
    pagination: firstPage.pagination,
  };
}
