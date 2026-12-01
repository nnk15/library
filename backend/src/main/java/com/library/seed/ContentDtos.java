package com.library.seed;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

public final class ContentDtos {

    private ContentDtos() {
    }

    public record CategorySeed(
        String slug,
        String name,
        String description
    ) {
    }

    public record BookSeed(
        @JsonProperty("demo_code") String demoCode,
        String title,
        String slug,
        @JsonProperty("author_name") String authorName,
        String language,
        List<String> categories,
        String description,
        @JsonProperty("cover_image_url") String coverImageUrl,
        @JsonProperty("reading_status") String readingStatus,
        @JsonProperty("publish_status") String publishStatus,
        @JsonProperty("is_featured") boolean featured,
        @JsonProperty("source_note") String sourceNote,
        @JsonProperty("license_info") String licenseInfo
    ) {
    }

    public record ChapterSeed(
        @JsonProperty("book_slug") String bookSlug,
        @JsonProperty("chapter_number") int chapterNumber,
        @JsonProperty("chapter_slug") String chapterSlug,
        String title,
        @JsonProperty("publish_status") String publishStatus,
        String content
    ) {
    }

    public record RightsEntry(
        @JsonProperty("demo_code") String demoCode,
        String slug,
        @JsonProperty("review_status") String reviewStatus
    ) {
    }

    public record RightsRegister(
        List<RightsEntry> entries
    ) {
    }

    public record SystemCopyFile(
        @JsonProperty("system_pages") Map<String, Object> systemPages,
        @JsonProperty("ui_copy") UiCopy uiCopy
    ) {
        public record UiCopy(Map<String, String> exceptions) {
        }
    }

    public record ValidatedBundle(
        List<CategorySeed> categories,
        List<BookSeed> books,
        List<ChapterSeed> chapters
    ) {
    }
}
