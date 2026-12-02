package com.library.seed;

import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import com.library.common.enums.ReadingStatus;
import com.library.seed.ContentDtos.BookSeed;
import com.library.seed.ContentDtos.CategorySeed;
import com.library.seed.ContentDtos.ChapterSeed;
import com.library.seed.ContentDtos.RightsEntry;
import com.library.seed.ContentDtos.RightsRegister;
import com.library.seed.ContentDtos.SystemCopyFile;
import com.library.seed.ContentDtos.ValidatedBundle;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Kiểm chứng 5 file JSON Bước 5 theo DV-01 -> DV-14 trước khi nạp vào Database.
 */
@Service
public class ContentValidationService {

    private final ObjectMapper objectMapper;

    public ContentValidationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ValidatedBundle validateAll(Path contentDir) throws IOException {
        List<String> errors = new ArrayList<>();

        Path catsPath = contentDir.resolve("categories.json");
        Path booksPath = contentDir.resolve("demo").resolve("books.json");
        Path chapsPath = contentDir.resolve("demo").resolve("chapters.json");
        Path sysPath = contentDir.resolve("system").resolve("pages-and-copy.json");
        Path rightsPath = contentDir.resolve("rights-register.json");

        for (Path p : List.of(catsPath, booksPath, chapsPath, sysPath, rightsPath)) {
            if (!Files.exists(p)) {
                throw new IllegalStateException("Missing required content file: " + p.toAbsolutePath());
            }
            String raw = Files.readString(p, StandardCharsets.UTF_8);
            if (!Normalizer.isNormalized(raw, Normalizer.Form.NFC)) {
                errors.add("DV-01: File is not Unicode NFC normalized: " + p.getFileName());
            }
        }

        List<CategorySeed> categories = objectMapper.readValue(
            Files.readString(catsPath, StandardCharsets.UTF_8), new TypeReference<>() {}
        );
        List<BookSeed> books = objectMapper.readValue(
            Files.readString(booksPath, StandardCharsets.UTF_8), new TypeReference<>() {}
        );
        List<ChapterSeed> chapters = objectMapper.readValue(
            Files.readString(chapsPath, StandardCharsets.UTF_8), new TypeReference<>() {}
        );
        SystemCopyFile sys = objectMapper.readValue(
            Files.readString(sysPath, StandardCharsets.UTF_8), SystemCopyFile.class
        );
        RightsRegister rights = objectMapper.readValue(
            Files.readString(rightsPath, StandardCharsets.UTF_8), RightsRegister.class
        );

        // DV-02..04: Categories unique slugs, case-insensitive names & V1 VARCHAR limits
        Set<String> catSlugs = new HashSet<>();
        Set<String> catLowerNames = new HashSet<>();
        for (CategorySeed c : categories) {
            if (c.slug() == null || c.slug().isBlank() || c.slug().length() > 120 || !catSlugs.add(c.slug())) {
                errors.add("DV-02: Invalid, oversized (>120), or duplicate category slug: " + c.slug());
            }
            if (c.name() == null || c.name().isBlank()) {
                errors.add("DV-02: Blank category name for slug: " + c.slug());
            } else if (c.name().length() > 100) {
                errors.add("DV-02: Category name exceeds 100 chars for slug: " + c.slug());
            } else if (!catLowerNames.add(c.name().trim().toLowerCase(Locale.ROOT))) {
                errors.add("DV-02: Duplicate category name (case-insensitive): " + c.name());
            }
        }

        // DV-12: Rights register map
        Map<String, String> rightsBySlug = new HashMap<>();
        if (rights.entries() != null) {
            for (RightsEntry r : rights.entries()) {
                rightsBySlug.put(r.slug(), r.reviewStatus());
            }
        }

        // DV-03..09: Books
        Set<String> bookSlugs = new HashSet<>();
        Set<String> demoCodes = new HashSet<>();
        for (BookSeed b : books) {
            if (b.title() == null || b.title().isBlank()) {
                errors.add("DV-03: Missing or blank book title for slug: " + b.slug());
            } else if (b.title().length() > 255) {
                errors.add("DV-03: Book title exceeds 255 chars for slug: " + b.slug());
            }
            if (b.slug() == null || b.slug().isBlank() || b.slug().length() > 280 || !bookSlugs.add(b.slug())) {
                errors.add("DV-03: Invalid, oversized (>280), or duplicate book slug: " + b.slug());
            }
            if (b.authorName() != null && b.authorName().length() > 150) {
                errors.add("DV-03: Book author_name exceeds 150 chars for slug: " + b.slug());
            }
            if (b.description() == null || b.description().isBlank()) {
                errors.add("DV-03: Missing or blank book description for slug: " + b.slug());
            }
            if (b.demoCode() != null && !demoCodes.add(b.demoCode())) {
                errors.add("DV-03: Duplicate demo_code: " + b.demoCode());
            }
            if (b.categories() == null || b.categories().isEmpty()) {
                errors.add("DV-05: Book has no categories: " + b.slug());
            } else {
                for (String cs : b.categories()) {
                    if (!catSlugs.contains(cs)) {
                        errors.add("DV-04: Book " + b.slug() + " references unknown category: " + cs);
                    }
                }
            }
            if (b.language() == null || b.language().isBlank()) {
                errors.add("DV-08: Missing language in book: " + b.slug());
            } else {
                try {
                    BookLanguage.fromDbValue(b.language());
                } catch (IllegalArgumentException ex) {
                    errors.add("DV-08: Invalid language in book " + b.slug() + ": " + b.language());
                }
            }
            if (b.readingStatus() == null || b.readingStatus().isBlank()) {
                errors.add("DV-09: Missing reading_status in book: " + b.slug());
            } else {
                try {
                    ReadingStatus.fromDbValue(b.readingStatus());
                } catch (IllegalArgumentException ex) {
                    errors.add("DV-09: Invalid reading_status in book " + b.slug() + ": " + b.readingStatus());
                }
            }
            if (b.publishStatus() == null || b.publishStatus().isBlank()) {
                errors.add("DV-09: Missing publish_status in book: " + b.slug());
            } else {
                try {
                    PublishStatus.fromDbValue(b.publishStatus());
                } catch (IllegalArgumentException ex) {
                    errors.add("DV-09: Invalid publish_status in book " + b.slug() + ": " + b.publishStatus());
                }
            }
            if ("published".equalsIgnoreCase(b.publishStatus()) && !"Approved".equals(rightsBySlug.get(b.slug()))) {
                errors.add("DV-12: Published book missing Approved rights entry: " + b.slug());
            }
        }

        // DV-06..11: Chapters
        Set<String> chNumKeys = new HashSet<>();
        Set<String> chSlugKeys = new HashSet<>();
        Map<String, Integer> publishedChaptersPerBook = new HashMap<>();
        for (ChapterSeed ch : chapters) {
            if (!bookSlugs.contains(ch.bookSlug())) {
                errors.add("DV-06: Chapter references unknown book_slug: " + ch.bookSlug());
            }
            if (ch.title() == null || ch.title().isBlank()) {
                errors.add("DV-07: Missing or blank chapter title: " + ch.bookSlug() + "#" + ch.chapterNumber());
            } else if (ch.title().length() > 255) {
                errors.add("DV-07: Chapter title exceeds 255 chars: " + ch.bookSlug() + "#" + ch.chapterNumber());
            }
            if (ch.chapterNumber() <= 0 || !chNumKeys.add(ch.bookSlug() + ":" + ch.chapterNumber())) {
                errors.add("DV-07: Invalid or duplicate chapter_number: " + ch.bookSlug() + "#" + ch.chapterNumber());
            }
            if (ch.chapterSlug() == null || ch.chapterSlug().isBlank() || ch.chapterSlug().length() > 280 || !chSlugKeys.add(ch.bookSlug() + ":" + ch.chapterSlug())) {
                errors.add("DV-07: Invalid, oversized (>280), or duplicate chapter_slug: " + ch.bookSlug() + "/" + ch.chapterSlug());
            }
            if (ch.content() == null) {
                errors.add("DV-11: Missing chapter content (must be non-null): " + ch.bookSlug() + "/" + ch.chapterSlug());
            } else if (ch.content().getBytes(StandardCharsets.UTF_8).length > 512 * 1024) {
                errors.add("DV-11: Chapter content exceeds 512 KiB limit: " + ch.bookSlug() + "/" + ch.chapterSlug());
            }
            if (ch.publishStatus() == null || ch.publishStatus().isBlank()) {
                errors.add("DV-09: Missing publish_status in chapter: " + ch.bookSlug() + "/" + ch.chapterSlug());
                continue;
            }
            PublishStatus ps;
            try {
                ps = PublishStatus.fromDbValue(ch.publishStatus());
            } catch (IllegalArgumentException ex) {
                errors.add("DV-09: Invalid publish_status in chapter " + ch.bookSlug() + "/" + ch.chapterSlug());
                continue;
            }
            if (ps == PublishStatus.PUBLISHED) {
                if (ch.content() == null || ch.content().isBlank()) {
                    errors.add("DV-11: Published chapter has blank content: " + ch.bookSlug() + "/" + ch.chapterSlug());
                }
                publishedChaptersPerBook.merge(ch.bookSlug(), 1, Integer::sum);
            }
        }

        for (BookSeed b : books) {
            if ("published".equalsIgnoreCase(b.publishStatus()) && publishedChaptersPerBook.getOrDefault(b.slug(), 0) == 0) {
                errors.add("DV-10: Published book has zero published chapters: " + b.slug());
            }
        }

        // DV-13: 4 system pages & exceptions
        for (String reqPage : List.of("about", "terms", "privacy", "credits")) {
            if (sys.systemPages() == null || !sys.systemPages().containsKey(reqPage)) {
                errors.add("DV-13: Missing system page: " + reqPage);
            }
        }
        if (sys.uiCopy() == null || sys.uiCopy().exceptions() == null || sys.uiCopy().exceptions().size() < 25) {
            errors.add("DV-13: Expected at least 25 exception copy keys (EX-01..25).");
        }

        if (!errors.isEmpty()) {
            throw new IllegalStateException("Content validation failed:\n - " + String.join("\n - ", errors));
        }
        return new ValidatedBundle(categories, books, chapters);
    }
}
