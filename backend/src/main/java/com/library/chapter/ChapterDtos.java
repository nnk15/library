package com.library.chapter;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

public final class ChapterDtos {

    private ChapterDtos() {
    }

    public record AdminChapterSummaryDto(
        UUID id,
        UUID bookId,
        int chapterNumber,
        String chapterSlug,
        String title,
        String publishStatus,
        Instant firstPublishedAt,
        long contentBytes,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static AdminChapterSummaryDto from(ChapterRepository.AdminChapterSummaryRow row) {
            return new AdminChapterSummaryDto(
                row.getId(),
                row.getBookId(),
                row.getChapterNumber(),
                row.getChapterSlug(),
                row.getTitle(),
                row.getPublishStatus(),
                row.getFirstPublishedAt(),
                row.getContentBytes(),
                row.getCreatedAt(),
                row.getUpdatedAt()
            );
        }

        public static AdminChapterSummaryDto from(Chapter chapter) {
            long bytes = chapter.getContent() == null
                ? 0L
                : chapter.getContent().getBytes(StandardCharsets.UTF_8).length;
            return new AdminChapterSummaryDto(
                chapter.getId(),
                chapter.getBook().getId(),
                chapter.getChapterNumber(),
                chapter.getChapterSlug(),
                chapter.getTitle(),
                chapter.getPublishStatus().getDbValue(),
                chapter.getFirstPublishedAt(),
                bytes,
                chapter.getCreatedAt(),
                chapter.getUpdatedAt()
            );
        }
    }

    public record AdminChapterDetailDto(
        UUID id,
        UUID bookId,
        int chapterNumber,
        String chapterSlug,
        String title,
        String content,
        String publishStatus,
        Instant firstPublishedAt,
        long contentBytes,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static AdminChapterDetailDto from(Chapter chapter) {
            long bytes = chapter.getContent() == null
                ? 0L
                : chapter.getContent().getBytes(StandardCharsets.UTF_8).length;
            return new AdminChapterDetailDto(
                chapter.getId(),
                chapter.getBook().getId(),
                chapter.getChapterNumber(),
                chapter.getChapterSlug(),
                chapter.getTitle(),
                chapter.getContent(),
                chapter.getPublishStatus().getDbValue(),
                chapter.getFirstPublishedAt(),
                bytes,
                chapter.getCreatedAt(),
                chapter.getUpdatedAt()
            );
        }
    }

    public record ChapterStatusChangeDto(
        AdminChapterDetailDto chapter,
        String bookPublishStatus,
        boolean bookAutoHidden,
        Instant bookLatestChapterAt
    ) {
    }

    /**
     * Creates a new chapter in DRAFT state (never updates book.latestChapterAt per BR-19).
     * Content UTF-8 byte ceiling (512 KiB) is enforced in ChapterService after NFC + LF normalization.
     */
    public record CreateChapterRequest(
        Integer chapterNumber,

        @NotBlank(message = "Tiêu đề chương không được để trống.")
        @Size(max = 1020, message = "Tiêu đề chương vượt quá giới hạn cho phép.")
        String title,

        @Size(max = 560, message = "Slug chương vượt quá giới hạn cho phép.")
        String chapterSlug,

        String content
    ) {
    }

    /**
     * True partial PATCH for chapter edits.
     * Deliberately excludes chapterSlug (immutable after creation per §2.3.1) and publishStatus (use PATCH /status).
     */
    public static final class UpdateChapterRequest {

        private Integer chapterNumber;
        private boolean chapterNumberPresent;

        @Size(max = 1020, message = "Tiêu đề chương vượt quá giới hạn cho phép.")
        private String title;
        private boolean titlePresent;

        private String content;
        private boolean contentPresent;

        public UpdateChapterRequest() {
        }

        @JsonSetter("chapterNumber")
        public void setChapterNumber(Integer chapterNumber) {
            this.chapterNumber = chapterNumber;
            this.chapterNumberPresent = true;
        }

        @JsonSetter("title")
        public void setTitle(String title) {
            this.title = title;
            this.titlePresent = true;
        }

        @JsonSetter("content")
        public void setContent(String content) {
            this.content = content;
            this.contentPresent = true;
        }

        public Integer getChapterNumber() { return chapterNumber; }
        public boolean isChapterNumberPresent() { return chapterNumberPresent; }
        public String getTitle() { return title; }
        public boolean isTitlePresent() { return titlePresent; }
        public String getContent() { return content; }
        public boolean isContentPresent() { return contentPresent; }
    }

    public record UpdateChapterStatusRequest(
        @NotBlank(message = "Trạng thái xuất bản không được để trống.")
        String publishStatus
    ) {
    }

    public record ReorderChapterRequest(
        @NotBlank(message = "Hướng sắp xếp không được để trống (up hoặc down).")
        String direction
    ) {
    }
}
