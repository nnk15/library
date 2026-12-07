import type { PublicBookSummaryDto } from '@/lib/public-types';
import { fetchBackendServer } from '@/lib/server-api';
import { BookCard } from './BookCard';

export async function RelatedBooks({ slug, title }: { slug: string; title: string }) {
  const result = await fetchBackendServer<PublicBookSummaryDto[]>(
    `/api/v1/books/${encodeURIComponent(slug)}/recommendations`,
  );
  if (!result.ok || result.data.length === 0) return null;

  return (
    <section aria-labelledby="related-books-heading" style={{ marginBlock: 'var(--space-5)' }}>
      <h2 id="related-books-heading">{title}</h2>
      <div className="book-grid">
        {result.data.map(book => <BookCard key={book.id} book={book} />)}
      </div>
    </section>
  );
}
