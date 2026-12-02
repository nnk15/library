package com.library.category;

import com.fasterxml.jackson.annotation.JsonSetter;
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

    /**
     * Raw payload ceilings allow NFD-decomposed Vietnamese text to reach CategoryService,
     * where exact 1..100 (name), 1..120 (slug), and <= 1000 (description) limits are enforced AFTER NFC normalization.
     */
    public record CreateCategoryRequest(
        @NotBlank(message = "Tên thể loại không được để trống.")
        @Size(max = 400, message = "Tên thể loại vượt quá giới hạn cho phép.")
        String name,

        @Size(max = 240, message = "Slug vượt quá giới hạn cho phép.")
        String slug,

        @Size(max = 4000, message = "Mô tả vượt quá giới hạn cho phép.")
        String description
    ) {
    }

    /**
     * True partial PATCH payload: distinguishes omitted JSON properties from explicitly provided values.
     * - Omitted fields preserve existing database values.
     * - Explicitly sending description as null or "" clears description to null.
     * - Omitted or blank slug preserves the existing stable slug (§2.3.1).
     */
    public static final class UpdateCategoryRequest {

        @Size(max = 400, message = "Tên thể loại vượt quá giới hạn cho phép.")
        private String name;
        private boolean namePresent;

        @Size(max = 240, message = "Slug vượt quá giới hạn cho phép.")
        private String slug;
        private boolean slugPresent;

        @Size(max = 4000, message = "Mô tả vượt quá giới hạn cho phép.")
        private String description;
        private boolean descriptionPresent;

        public UpdateCategoryRequest() {
        }

        @JsonSetter("name")
        public void setName(String name) {
            this.name = name;
            this.namePresent = true;
        }

        @JsonSetter("slug")
        public void setSlug(String slug) {
            this.slug = slug;
            this.slugPresent = true;
        }

        @JsonSetter("description")
        public void setDescription(String description) {
            this.description = description;
            this.descriptionPresent = true;
        }

        public String getName() { return name; }
        public boolean isNamePresent() { return namePresent; }
        public String getSlug() { return slug; }
        public boolean isSlugPresent() { return slugPresent; }
        public String getDescription() { return description; }
        public boolean isDescriptionPresent() { return descriptionPresent; }
    }
}
