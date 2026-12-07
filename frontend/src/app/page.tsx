import { ArrowRight, BookOpen, ChevronRight, Flame, Sparkles, Users } from 'lucide-react';
import Link from 'next/link';
import copy from '@/content/pages-and-copy.json';
import { AuthorPortrait } from '@/components/AuthorPortrait';
import { BookCard } from '@/components/BookCard';
import cardStyles from '@/components/BookCard.module.css';
import { BookCover } from '@/components/BookCover';
import { PublicShell } from '@/components/PublicShell';
import { RelatedBooks } from '@/components/RelatedBooks';
import { TopBooksSidebar } from '@/components/TopBooksSidebar';
import { selectSpotlightAuthors, slugifyAuthorName } from '@/lib/authors';
import { READING_STATUS_LABELS } from '@/lib/book-schemas';
import type { PublicCategoryDto } from '@/lib/category-client';
import type { PublicBookSummaryDto } from '@/lib/public-types';
import { fetchBackendServer } from '@/lib/server-api';
import styles from './HomePage.module.css';

export const dynamic = 'force-dynamic';

export default async function HomePage() {
  const [featuredRes, latestRes, categoriesRes, todayRes, weekRes] = await Promise.all([
    fetchBackendServer<PublicBookSummaryDto[]>('/api/v1/books?sort=featured&page=1&pageSize=12'),
    fetchBackendServer<PublicBookSummaryDto[]>('/api/v1/books?sort=latest&page=1&pageSize=12'),
    fetchBackendServer<PublicCategoryDto[]>('/api/v1/categories'),
    fetchBackendServer<PublicBookSummaryDto[]>('/api/v1/books?sort=views&period=day&pageSize=6'),
    fetchBackendServer<PublicBookSummaryDto[]>('/api/v1/books?sort=views&period=week&pageSize=6'),
  ]);

  const allFeaturedBooks = featuredRes.ok ? featuredRes.data : [];
  const allLatestBooks = latestRes.ok ? latestRes.data : [];
  const featuredBooks = allFeaturedBooks.slice(0, 4);
  const latestBooks = allLatestBooks.slice(0, 8);
  const categories = categoriesRes.ok ? categoriesRes.data : [];
  const backendUnavailable = !featuredRes.ok && !latestRes.ok && !categoriesRes.ok;

  const totalPublishedBooks =
    (latestRes.ok ? latestRes.pagination?.totalItems : undefined) ?? allLatestBooks.length;

  const spotlightBook = featuredBooks[0] ?? latestBooks[0] ?? null;

  // Build up to 6 unique spotlight authors from loaded books (zero extra network round-trips)
  const uniqueSampleBooks: PublicBookSummaryDto[] = [];
  const seenBookIds = new Set<string>();
  for (const book of [...allFeaturedBooks, ...allLatestBooks]) {
    if (!seenBookIds.has(book.id)) {
      seenBookIds.add(book.id);
      uniqueSampleBooks.push(book);
    }
  }
  const spotlightAuthors = selectSpotlightAuthors(uniqueSampleBooks, 6);

  const dayBooks = todayRes.ok && todayRes.data.length > 0 ? todayRes.data : allLatestBooks.slice(0, 6);
  const weekHasViews = weekRes.ok && weekRes.data.some((book) => (book.viewCount ?? 0) > 0);
  const weekBooks = weekHasViews
    ? weekRes.data
    : [...uniqueSampleBooks]
        .sort((a, b) => {
          if (a.featured !== b.featured) return a.featured ? -1 : 1;
          return b.publishedChapterCount - a.publishedChapterCount;
        })
        .slice(0, 6);
  const allHasViews = allFeaturedBooks.some((book) => (book.viewCount ?? 0) > 0);
  const allTimeBooks = allHasViews
    ? allFeaturedBooks.slice(0, 6)
    : [...uniqueSampleBooks]
        .sort((a, b) => {
          if (b.publishedChapterCount !== a.publishedChapterCount) {
            return b.publishedChapterCount - a.publishedChapterCount;
          }
          if (a.featured !== b.featured) return a.featured ? -1 : 1;
          return a.title.localeCompare(b.title, 'vi');
        })
        .slice(0, 6);

  return (
    <PublicShell
      rightSidebar={
        <TopBooksSidebar
          rankings={{
            day: dayBooks,
            week: weekBooks,
            all: allTimeBooks,
          }}
        />
      }
    >
      <div className={styles.homeStack}>
        {/* Editorial Hero Showcase */}
        <section className={`${styles.hero} ${spotlightBook ? '' : styles.heroSingle}`}>
          <div className={styles.heroContent}>
            <span className={styles.heroEyebrow}>
              <Sparkles size={13} aria-hidden="true" />
              <span>Thư viện đọc sách phi thương mại</span>
            </span>

            <h1 className={styles.heroTitle}>
              Đọc chậm lại giữa kho tàng văn học Việt Nam &amp; Thế giới
            </h1>

            <p className={styles.heroDesc}>{copy.seo_templates.home.description}</p>

            <div className={styles.heroActions}>
              <Link href="/books" className={styles.ctaPrimary}>
                <BookOpen size={17} aria-hidden="true" />
                <span>Khám phá kho sách</span>
                <ArrowRight size={16} aria-hidden="true" />
              </Link>
              <Link href="/books?sort=featured" className={styles.ctaSecondary}>
                <Flame size={16} aria-hidden="true" />
                <span>Tác phẩm nổi bật</span>
              </Link>
            </div>

            <div className={styles.heroStats}>
              {totalPublishedBooks > 0 && (
                <div className={styles.statItem}>
                  <span className={styles.statValue}>{totalPublishedBooks}</span>
                  <span className={styles.statLabel}>Tác phẩm công bố</span>
                </div>
              )}
              {categories.length > 0 && (
                <div className={styles.statItem}>
                  <span className={styles.statValue}>{categories.length}</span>
                  <span className={styles.statLabel}>Thể loại văn học</span>
                </div>
              )}
              <div className={styles.statItem}>
                <span className={styles.statValue}>100%</span>
                <span className={styles.statLabel}>Miễn phí · Không quảng cáo</span>
              </div>
            </div>
          </div>

          {spotlightBook && (
            <article className={styles.spotlightCard} aria-label="Tác phẩm đề xuất hôm nay">
              <span className={styles.spotlightTag}>
                <Sparkles size={13} aria-hidden="true" />
                <span>Đề xuất hôm nay</span>
              </span>

              <div className={styles.spotlightBody}>
                <Link
                  href={`/books/${encodeURIComponent(spotlightBook.slug)}`}
                  className={styles.spotlightCoverLink}
                  aria-label={`Xem chi tiết ${spotlightBook.title}`}
                >
                  <BookCover
                    title={spotlightBook.title}
                    authorName={spotlightBook.authorName}
                    language={spotlightBook.language}
                    coverImageUrl={spotlightBook.coverImageUrl}
                    variant="card"
                  />
                </Link>

                <div className={styles.spotlightInfo}>
                  <Link
                    href={`/books/${encodeURIComponent(spotlightBook.slug)}`}
                    className={styles.spotlightTitle}
                  >
                    {spotlightBook.title}
                  </Link>

                  <Link
                    href={`/authors/${encodeURIComponent(slugifyAuthorName(spotlightBook.authorName))}`}
                    className={styles.spotlightAuthor}
                  >
                    {spotlightBook.authorName}
                  </Link>

                  <div className={styles.spotlightBadges}>
                    <span className={styles.badgeNeutral}>{spotlightBook.language.toUpperCase()}</span>
                    <span className={styles.badgeInfo}>
                      {READING_STATUS_LABELS[spotlightBook.readingStatus]}
                    </span>
                    <span className={styles.badgeNeutral}>
                      {spotlightBook.publishedChapterCount} chương
                    </span>
                  </div>

                  <Link
                    href={`/books/${encodeURIComponent(spotlightBook.slug)}`}
                    className={styles.spotlightCta}
                  >
                    <span>Đọc tác phẩm</span>
                    <ArrowRight size={14} aria-hidden="true" />
                  </Link>
                </div>
              </div>
            </article>
          )}
        </section>

        {backendUnavailable && (
          <div role="alert" className={styles.errorAlert}>
            {copy.ui_copy.exceptions['EX-21']}
          </div>
        )}

        {/* Featured Books */}
        {featuredBooks.length > 0 && (
          <section className={styles.section} aria-labelledby="section-featured">
            <div className={styles.sectionHeader}>
              <div className={styles.sectionTitleGroup}>
                <span className={styles.sectionEyebrow}>Tuyển chọn</span>
                <h2 id="section-featured" className={styles.sectionTitle}>
                  Sách nổi bật
                </h2>
                <p className={styles.sectionSubtitle}>
                  Những tác phẩm giàu giá trị nghệ thuật được tuyển chọn trên Library
                </p>
              </div>
              <Link href="/books?sort=featured" className={styles.sectionLink}>
                <span>Xem tất cả</span>
                <ArrowRight size={14} aria-hidden="true" />
              </Link>
            </div>

            <div className={cardStyles.grid}>
              {featuredBooks.map((book) => (
                <BookCard key={book.id} book={book} />
              ))}
            </div>
          </section>
        )}

        {/* Latest Updated Books */}
        <section className={styles.section} aria-labelledby="section-latest">
          <div className={styles.sectionHeader}>
            <div className={styles.sectionTitleGroup}>
              <span className={styles.sectionEyebrow}>Cập nhật mới</span>
              <h2 id="section-latest" className={styles.sectionTitle}>
                Mới cập nhật
              </h2>
              <p className={styles.sectionSubtitle}>
                Các tác phẩm và chương mới nhất vừa được bổ sung vào kho sách
              </p>
            </div>
            <Link href="/books?sort=latest" className={styles.sectionLink}>
              <span>Xem kho sách</span>
              <ArrowRight size={14} aria-hidden="true" />
            </Link>
          </div>

          {latestBooks.length > 0 ? (
            <div className={cardStyles.grid}>
              {latestBooks.map((book) => (
                <BookCard key={book.id} book={book} />
              ))}
            </div>
          ) : (
            !backendUnavailable && (
              <p className={styles.emptyNotice}>Chưa có tác phẩm nào được công bố trong thư viện.</p>
            )
          )}
        </section>

        {/* Spotlight Authors */}
        {spotlightBook && <RelatedBooks slug={spotlightBook.slug} title="Có thể bạn cũng thích" />}

        {spotlightAuthors.length > 0 && (
          <section className={styles.section} aria-labelledby="section-authors">
            <div className={styles.sectionHeader}>
              <div className={styles.sectionTitleGroup}>
                <span className={styles.sectionEyebrow}>Gương mặt văn học</span>
                <h2 id="section-authors" className={styles.sectionTitle}>
                  Tác giả tiêu biểu
                </h2>
                <p className={styles.sectionSubtitle}>
                  Tìm hiểu chân dung, tiểu sử và các tác phẩm đặc sắc của từng nhà văn
                </p>
              </div>
              <Link href="/authors" className={styles.sectionLink}>
                <Users size={14} aria-hidden="true" />
                <span>Tất cả tác giả</span>
                <ArrowRight size={14} aria-hidden="true" />
              </Link>
            </div>

            <div className={styles.authorsGrid}>
              {spotlightAuthors.map((author) => (
                <Link
                  key={author.slug}
                  href={`/authors/${encodeURIComponent(author.slug)}`}
                  className={styles.authorCard}
                >
                  <AuthorPortrait
                    name={author.name}
                    portraitUrl={author.portraitUrl}
                    variant="card"
                  />
                  <div className={styles.authorInfo}>
                    <h3 className={styles.authorName}>{author.name}</h3>
                    <span className={styles.authorMeta}>
                      {author.nationality} · {author.lifespan}
                    </span>
                    <span className={styles.authorEra}>{author.eraOrStyle}</span>
                  </div>
                </Link>
              ))}
            </div>
          </section>
        )}

        {/* Explore Categories */}
        {categories.length > 0 && (
          <section id="categories" className={styles.section} aria-labelledby="section-categories">
            <div className={styles.sectionHeader}>
              <div className={styles.sectionTitleGroup}>
                <span className={styles.sectionEyebrow}>Phân loại</span>
                <h2 id="section-categories" className={styles.sectionTitle}>
                  Khám phá thể loại
                </h2>
                <p className={styles.sectionSubtitle}>
                  Chọn thể loại yêu thích để lọc nhanh các đầu sách phù hợp với tâm trạng đọc hôm nay
                </p>
              </div>
              <Link href="/books" className={styles.sectionLink}>
                <span>Tất cả thể loại</span>
                <ArrowRight size={14} aria-hidden="true" />
              </Link>
            </div>

            <div className={styles.categoriesGrid}>
              {categories.map((cat) => (
                <Link
                  key={cat.id}
                  href={`/books?category=${encodeURIComponent(cat.slug)}`}
                  className={styles.categoryCard}
                >
                  <span className={styles.categoryCardBody}>
                    <span className={styles.categoryCardName}>{cat.name}</span>
                    <span className={styles.categoryCardCount}>
                      {cat.publishedBookCount} tác phẩm
                    </span>
                  </span>
                  <ChevronRight size={17} aria-hidden="true" className={styles.categoryCardArrow} />
                </Link>
              ))}
            </div>
          </section>
        )}
      </div>
    </PublicShell>
  );
}
