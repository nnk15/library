package com.library.category;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class CategoryDtos {

    private CategoryDtos() {
    }

    public record PublicCategoryDto(
        UUID id,
        String name,
        String slug,
        String description,
        long publishedBookCount
    ) {
        public static PublicCategoryDto from(CategoryRepository.PublicCategoryRow row) {
            return new PublicCategoryDto(
                row.getId(),
                row.getName(),
                row.getSlug(),
                row.getDescription(),
                row.getPublishedBookCount()
            );
        }
    }

    public record AdminCategoryDto(
        UUID id,
        String name,
        String slug,
        String description,
        long bookCount,
        Instant createdAt,
        Instant updatedAt
    ) {
        public static AdminCategoryDto from(CategoryRepository.AdminCategoryRow row) {
            return new AdminCategoryDto(
                row.getId(),
                row.getName(),
                row.getSlug(),
                row.getDescription(),
                row.getBookCount(),
                row.getCreatedAt(),
                row.getUpdatedAt()
            );
        }

        public static AdminCategoryDto from(Category category, long bookCount) {
            return new AdminCategoryDto(
                category.getId(),
                category.getName(),
                category.getSlug(),
                category.getDescription(),
                bookCount,
                category.getCreatedAt(),
                category.getUpdatedAt()
            );
        }
    }

    public record CreateCategoryRequest(
        @NotBlank(message = "Tên thể loại không được để trống.")
        @Size(max = 100, message = "Tên thể loại tối đa 100 ký tự.")
        String name,

        @Size(max = 120, message = "Slug tối đa 120 ký tự.")
        String slug,

        @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự.")
        String description
    ) {
    }

    public record UpdateCategoryRequest(
        @NotBlank(message = "Tên thể loại không được để trống.")
        @Size(max = 100, message = "Tên thể loại tối đa 100 ký tự.")
        String name,

        @Size(max = 120, message = "Slug tối đa 120 ký tự.")
        String slug,

        @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự.")
        String description
    ) {
    }
}
