package com.library.book;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.library.category.Category;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class BookDtos {

    private BookDtos() {
    }

    public record BookCategoryRefDto(
        UUID id,
        String name,
        String slug
    ) {
        public static BookCategoryRefDto from(Category category) {
            return new BookCategoryRefDto(category.getId(), category.getName(), category.getSlug());
        }

        public static List<BookCategoryRefDto> sortedFrom(Book book) {
            return book.getCategories().stream()
                .sorted(Comparator
                    .comparing((Category c) -> c.getName().toLowerCase(Locale.ROOT))
                    .thenComparing(Category::getId))
                .map(BookCategoryRefDto::from)
                .toList();
        }
    }

    public record AdminBookSummaryDto(
        UUID id,
        String title,
        String slug,
        String authorName,
        String language,
        String coverImageUrl,
        String coverSource,
        String readingStatus,
        String publishStatus,
        boolean featured,
        List<BookCategoryRefDto> categories,
        long totalChapterCount,
        long publishedChapterCount,
        Instant latestChapterAt,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static AdminBookSummaryDto from(Book book, long totalChapterCount, long publishedChapterCount) {
            return new AdminBookSummaryDto(
                book.getId(),
                book.getTitle(),
                book.getSlug(),
                book.getAuthorName(),
                book.getLanguage().getDbValue(),
                book.getCoverImageUrl(),
                resolveCoverSource(book),
                book.getReadingStatus().getDbValue(),
                book.getPublishStatus().getDbValue(),
                book.isFeatured(),
                BookCategoryRefDto.sortedFrom(book),
                totalChapterCount,
                publishedChapterCount,
                book.getLatestChapterAt(),
                book.getCreatedAt(),
                book.getUpdatedAt()
            );
        }
    }

    public record AdminBookDetailDto(
        UUID id,
        String title,
        String slug,
        String authorName,
        String language,
        String description,
        String coverImageUrl,
        String coverSource,
        String sourceNote,
        String licenseInfo,
        String readingStatus,
        String publishStatus,
        boolean featured,
        List<BookCategoryRefDto> categories,
        long totalChapterCount,
        long publishedChapterCount,
        Instant latestChapterAt,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static AdminBookDetailDto from(Book book, long totalChapterCount, long publishedChapterCount) {
            return new AdminBookDetailDto(
                book.getId(),
                book.getTitle(),
                book.getSlug(),
                book.getAuthorName(),
                book.getLanguage().getDbValue(),
                book.getDescription(),
                book.getCoverImageUrl(),
                resolveCoverSource(book),
                book.getSourceNote(),
                book.getLicenseInfo(),
                book.getReadingStatus().getDbValue(),
                book.getPublishStatus().getDbValue(),
                book.isFeatured(),
                BookCategoryRefDto.sortedFrom(book),
                totalChapterCount,
                publishedChapterCount,
                book.getLatestChapterAt(),
                book.getCreatedAt(),
                book.getUpdatedAt()
            );
        }
    }

    public static String resolveCoverSource(Book book) {
        if (book.getCoverStorageKey() != null && !book.getCoverStorageKey().isBlank()) {
            return "uploaded";
        }
        if (book.getCoverImageUrl() != null && !book.getCoverImageUrl().isBlank()) {
            return "external_url";
        }
        return "none";
    }

    /**
     * Raw payload ceilings allow NFD-decomposed Vietnamese text to reach BookService,
     * where exact V1 VARCHAR limits are validated AFTER UTF-8 NFC normalization.
     * New books are always created in `draft` publishStatus (BR-07).
     */
    public record CreateBookRequest(
        @NotBlank(message = "Tên sách không được để trống.")
        @Size(max = 1020, message = "Tên sách vượt quá giới hạn cho phép.")
        String title,

        @Size(max = 560, message = "Slug vượt quá giới hạn cho phép.")
        String slug,

        @Size(max = 600, message = "Tên tác giả vượt quá giới hạn cho phép.")
        String authorName,

        @NotBlank(message = "Ngôn ngữ không được để trống.")
        String language,

        @NotBlank(message = "Mô tả sách không được để trống.")
        @Size(max = 20000, message = "Mô tả sách vượt quá giới hạn cho phép.")
        String description,

        @NotEmpty(message = "Vui lòng chọn ít nhất 1 thể loại cho sách.")
        List<UUID> categoryIds,

        String readingStatus,

        Boolean featured,

        @Size(max = 4000, message = "Ghi chú nguồn vượt quá giới hạn cho phép.")
        String sourceNote,

        @Size(max = 4000, message = "Thông tin giấy phép vượt quá giới hạn cho phép.")
        String licenseInfo,

        @Size(max = 2048, message = "URL ảnh bìa vượt quá giới hạn cho phép.")
        String coverImageUrl
    ) {
    }

    /**
     * True partial PATCH payload for book metadata (never alters publishStatus or latestChapterAt).
     * Omitted JSON properties preserve existing database values.
     */
    public static final class UpdateBookRequest {

        @Size(max = 1020, message = "Tên sách vượt quá giới hạn cho phép.")
        private String title;
        private boolean titlePresent;

        @Size(max = 560, message = "Slug vượt quá giới hạn cho phép.")
        private String slug;
        private boolean slugPresent;

        @Size(max = 600, message = "Tên tác giả vượt quá giới hạn cho phép.")
        private String authorName;
        private boolean authorNamePresent;

        private String language;
        private boolean languagePresent;

        @Size(max = 20000, message = "Mô tả sách vượt quá giới hạn cho phép.")
        private String description;
        private boolean descriptionPresent;

        private List<UUID> categoryIds;
        private boolean categoryIdsPresent;

        private String readingStatus;
        private boolean readingStatusPresent;

        private Boolean featured;
        private boolean featuredPresent;

        @Size(max = 4000, message = "Ghi chú nguồn vượt quá giới hạn cho phép.")
        private String sourceNote;
        private boolean sourceNotePresent;

        @Size(max = 4000, message = "Thông tin giấy phép vượt quá giới hạn cho phép.")
        private String licenseInfo;
        private boolean licenseInfoPresent;

        public UpdateBookRequest() {
        }

        @JsonSetter("title")
        public void setTitle(String title) {
            this.title = title;
            this.titlePresent = true;
        }

        @JsonSetter("slug")
        public void setSlug(String slug) {
            this.slug = slug;
            this.slugPresent = true;
        }

        @JsonSetter("authorName")
        public void setAuthorName(String authorName) {
            this.authorName = authorName;
            this.authorNamePresent = true;
        }

        @JsonSetter("language")
        public void setLanguage(String language) {
            this.language = language;
            this.languagePresent = true;
        }

        @JsonSetter("description")
        public void setDescription(String description) {
            this.description = description;
            this.descriptionPresent = true;
        }

        @JsonSetter("categoryIds")
        public void setCategoryIds(List<UUID> categoryIds) {
            this.categoryIds = categoryIds;
            this.categoryIdsPresent = true;
        }

        @JsonSetter("readingStatus")
        public void setReadingStatus(String readingStatus) {
            this.readingStatus = readingStatus;
            this.readingStatusPresent = true;
        }

        @JsonSetter("featured")
        public void setFeatured(Boolean featured) {
            this.featured = featured;
            this.featuredPresent = true;
        }

        @JsonSetter("sourceNote")
        public void setSourceNote(String sourceNote) {
            this.sourceNote = sourceNote;
            this.sourceNotePresent = true;
        }

        @JsonSetter("licenseInfo")
        public void setLicenseInfo(String licenseInfo) {
            this.licenseInfo = licenseInfo;
            this.licenseInfoPresent = true;
        }

        public String getTitle() { return title; }
        public boolean isTitlePresent() { return titlePresent; }
        public String getSlug() { return slug; }
        public boolean isSlugPresent() { return slugPresent; }
        public String getAuthorName() { return authorName; }
        public boolean isAuthorNamePresent() { return authorNamePresent; }
        public String getLanguage() { return language; }
        public boolean isLanguagePresent() { return languagePresent; }
        public String getDescription() { return description; }
        public boolean isDescriptionPresent() { return descriptionPresent; }
        public List<UUID> getCategoryIds() { return categoryIds; }
        public boolean isCategoryIdsPresent() { return categoryIdsPresent; }
        public String getReadingStatus() { return readingStatus; }
        public boolean isReadingStatusPresent() { return readingStatusPresent; }
        public Boolean getFeatured() { return featured; }
        public boolean isFeaturedPresent() { return featuredPresent; }
        public String getSourceNote() { return sourceNote; }
        public boolean isSourceNotePresent() { return sourceNotePresent; }
        public String getLicenseInfo() { return licenseInfo; }
        public boolean isLicenseInfoPresent() { return licenseInfoPresent; }
    }

    public record UpdateBookStatusRequest(
        @NotBlank(message = "Trạng thái xuất bản không được để trống.")
        String publishStatus
    ) {
    }

    public record UpdateBookCoverUrlRequest(
        @NotBlank(message = "URL ảnh bìa không được để trống.")
        @Size(max = 2048, message = "URL ảnh bìa không được vượt quá 2048 ký tự.")
        String coverImageUrl
    ) {
    }
}
