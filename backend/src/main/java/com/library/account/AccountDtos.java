package com.library.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AccountDtos {

    private AccountDtos() {
    }

    public record UpdateProfileRequest(
        @NotBlank(message = "Tên hiển thị không được để trống.")
        @Size(max = 400, message = "Tên hiển thị vượt quá giới hạn cho phép.")
        String displayName
    ) {
    }

    public record ChangePasswordRequest(
        @NotBlank(message = "Vui lòng nhập mật khẩu hiện tại.")
        @Size(max = 128, message = "Mật khẩu không được vượt quá 128 ký tự.")
        String currentPassword,

        @NotBlank(message = "Vui lòng nhập mật khẩu mới.")
        @Size(min = 8, max = 128, message = "Mật khẩu mới phải từ 8 đến 128 ký tự.")
        String newPassword
    ) {
    }

    public record CreateBookmarkRequest(
        @NotNull(message = "Mã sách không được để trống.")
        UUID bookId
    ) {
    }

    public record BookmarkStatusDto(boolean bookmarked) {
    }

    public record UpdateShelfRequest(@NotBlank String shelf) {}

    public record BookmarkItemDto(
        UUID bookId,
        String bookTitle,
        String bookSlug,
        String authorName,
        String language,
        String coverImageUrl,
        String readingStatus,
        boolean bookAvailable,
        String shelf,
        Instant bookmarkedAt
    ) {
    }

    public record UpsertHistoryRequest(
        @NotNull(message = "Mã chương không được để trống.")
        UUID chapterId
    ) {
    }

    public record HistoryItemDto(
        UUID bookId,
        String bookTitle,
        String bookSlug,
        String authorName,
        String language,
        String coverImageUrl,
        boolean bookAvailable,
        UUID lastChapterId,
        Integer lastChapterNumber,
        String lastChapterSlug,
        String lastChapterTitle,
        boolean chapterAvailable,
        Instant lastReadAt
    ) {
    }

    public record ResumeReadingDto(
        String status,
        String redirectUrl,
        String message,
        String bookSlug,
        String chapterSlug
    ) {
    }
}
