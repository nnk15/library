package com.library.admin;

import com.library.user.User;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {
    }

    public record AdminDashboardDto(
        long totalBooks,
        long publishedBooks,
        long draftBooks,
        long hiddenBooks,
        long totalCategories,
        long totalChapters,
        long publishedChapters,
        long totalReaders,
        long activeReaders,
        long lockedReaders
    ) {
    }

    public record AdminReaderDto(
        UUID id,
        String email,
        String displayName,
        String status,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static AdminReaderDto from(User user) {
            return new AdminReaderDto(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getStatus().getDbValue(),
                user.getCreatedAt(),
                user.getUpdatedAt()
            );
        }
    }

    public record UpdateReaderStatusRequest(
        @NotBlank(message = "Trạng thái tài khoản không được để trống (active hoặc locked).")
        String status
    ) {
    }
}
