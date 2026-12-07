package com.library.readingpro;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class ReadingProDtos {

    private ReadingProDtos() {}

    public record UpdatePositionRequest(
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 1) BigDecimal percentage
    ) {}

    public record Position(BigDecimal percentage) {}

    public record CreateNoteRequest(
        @NotNull UUID chapterId,
        @NotNull @PositiveOrZero Integer startOffset,
        @NotNull @Positive Integer endOffset,
        @NotBlank @Size(max = 1000) String quote,
        @NotNull @Size(max = 2000) String note,
        @NotNull @Pattern(regexp = "yellow|green|pink") String color
    ) {}

    public record UpdateNoteRequest(
        @NotNull @Size(max = 2000) String note,
        @NotNull @Pattern(regexp = "yellow|green|pink") String color
    ) {}

    public record Note(
        UUID id, UUID chapterId, int chapterNumber, String chapterTitle, String chapterSlug,
        String bookTitle, String bookSlug, boolean chapterAvailable,
        int startOffset, int endOffset, String quote, String note, String color, Instant createdAt
    ) {}
}
