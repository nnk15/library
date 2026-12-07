import type { BookCategoryRefDto } from './book-client.ts';
import type { BookLanguage, ReadingStatus } from './book-schemas.ts';

export interface PublicBookSummaryDto {
  id: string;
  title: string;
  slug: string;
  authorName: string;
  language: BookLanguage;
  coverImageUrl: string | null;
  readingStatus: ReadingStatus;
  featured: boolean;
  categories: BookCategoryRefDto[];
  publishedChapterCount: number;
  latestChapterAt: string | null;
  viewCount?: number | null;
}

export interface PublicBookDetailDto extends PublicBookSummaryDto {
  description: string;
  sourceNote: string | null;
  licenseInfo: string | null;
  firstChapterSlug: string | null;
}

export interface PublicChapterItemDto {
  id: string;
  chapterNumber: number;
  chapterSlug: string;
  title: string;
  firstPublishedAt: string | null;
}

export interface PublicChapterNavDto {
  chapterNumber: number;
  chapterSlug: string;
  title: string;
}

export interface PublicChapterReadDto {
  id: string;
  bookId: string;
  bookTitle: string;
  bookSlug: string;
  authorName: string;
  language: BookLanguage;
  chapterNumber: number;
  chapterSlug: string;
  title: string;
  content: string;
  firstPublishedAt: string | null;
  previousChapter: PublicChapterNavDto | null;
  nextChapter: PublicChapterNavDto | null;
  tocChapters: PublicChapterNavDto[];
}
