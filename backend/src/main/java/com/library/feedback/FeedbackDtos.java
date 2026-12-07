package com.library.feedback;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class FeedbackDtos {

    private FeedbackDtos() {}

    public record RatingRequest(@NotNull @Min(1) @Max(5) @Digits(integer = 1, fraction = 0) BigDecimal score) {}

    public record ReaderRating(Integer score) {}

    public record RatingSummary(double average, long count) {}

    public record CommentRequest(@NotBlank @Size(max = 2000) String body, UUID parentId) {}

    public record ReportRequest(@NotBlank @Size(max = 500) String reason) {}

    public record VisibilityRequest(@NotNull Boolean hidden) {}

    public record Comment(UUID id, String author, String body, Instant createdAt, long replyCount) {}

    public record ThreadPage(RatingSummary rating, List<Comment> comments) {}

    public record ModerationComment(
        UUID id, UUID parentId, String author, String body, Instant createdAt,
        String bookTitle, String chapterTitle, boolean hidden, boolean threadHidden,
        long reportCount, long openReportCount
    ) {}

    public record ModerationReport(String reporter, String reason, Instant createdAt, boolean resolved) {}
}
