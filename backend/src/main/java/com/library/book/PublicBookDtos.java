package com.library.book;

import com.library.book.BookDtos.BookCategoryRefDto;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PublicBookDtos {

    private PublicBookDtos() {
    }

    public record PublicBookSummaryDto(
        UUID id,
        String title,
        String slug,
        String authorName,
        String language,
        String coverImageUrl,
        String readingStatus,
        boolean featured,
        List<BookCategoryRefDto> categories,
        long publishedChapterCount,
        Instant latestChapterAt,
        Long viewCount
    ) {
        public static PublicBookSummaryDto from(Book book, long publishedChapterCount, Long viewCount) {
            return new PublicBookSummaryDto(
                book.getId(),
                book.getTitle(),
                book.getSlug(),
                book.getAuthorName(),
                book.getLanguage().getDbValue(),
                book.getCoverImageUrl(),
                book.getReadingStatus().getDbValue(),
                book.isFeatured(),
                BookCategoryRefDto.sortedFrom(book),
                publishedChapterCount,
                book.getLatestChapterAt(),
                viewCount
            );
        }
    }

    public record PublicBookDetailDto(
        UUID id,
        String title,
        String slug,
        String authorName,
        String language,
        String description,
        String coverImageUrl,
        String sourceNote,
        String licenseInfo,
        String readingStatus,
        boolean featured,
        List<BookCategoryRefDto> categories,
        long publishedChapterCount,
        String firstChapterSlug,
        Instant latestChapterAt
    ) {
        public static PublicBookDetailDto from(
            Book book,
            long publishedChapterCount,
            String firstChapterSlug
        ) {
            return new PublicBookDetailDto(
                book.getId(),
                book.getTitle(),
                book.getSlug(),
                book.getAuthorName(),
                book.getLanguage().getDbValue(),
                book.getDescription(),
                book.getCoverImageUrl(),
                book.getSourceNote(),
                book.getLicenseInfo(),
                book.getReadingStatus().getDbValue(),
                book.isFeatured(),
                BookCategoryRefDto.sortedFrom(book),
                publishedChapterCount,
                firstChapterSlug,
                book.getLatestChapterAt()
            );
        }
    }

    public record PublicChapterItemDto(
        UUID id,
        int chapterNumber,
        String chapterSlug,
        String title,
        Instant firstPublishedAt
    ) {
    }

    public record PublicChapterNavDto(
        int chapterNumber,
        String chapterSlug,
        String title
    ) {
    }

    public record PublicChapterReadDto(
        UUID id,
        UUID bookId,
        String bookTitle,
        String bookSlug,
        String authorName,
        String language,
        int chapterNumber,
        String chapterSlug,
        String title,
        String content,
        Instant firstPublishedAt,
        PublicChapterNavDto previousChapter,
        PublicChapterNavDto nextChapter,
        List<PublicChapterNavDto> tocChapters
    ) {
    }
}
