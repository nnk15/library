package com.library.book;

import com.library.book.PublicBookDtos.PublicBookDetailDto;
import com.library.book.PublicBookDtos.PublicBookSummaryDto;
import com.library.book.PublicBookDtos.PublicChapterItemDto;
import com.library.book.PublicBookDtos.PublicChapterNavDto;
import com.library.book.PublicBookDtos.PublicChapterReadDto;
import com.library.category.CategoryRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.TextNormalizer;
import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import com.library.common.enums.PublishStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public read-only catalog, book detail, and TOC service (Slice 06):
 * - Strictly enforces BR-09 / BR-10 / BR-23 (only publish_status = 'published' visible)
 * - Accent-insensitive search on books.search_text (pg_trgm) + category filter + latest/featured sort
 * - Default pagination: 12 books/page, 50 chapters/page; out-of-range page returns 404 (§2.3.3)
 */
@Service
@Transactional(readOnly = true)
public class PublicBookService {

    private static final int MAX_Q_LENGTH = 150;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_BOOKS_PAGE_SIZE = 24;
    private static final int MAX_CHAPTERS_PAGE_SIZE = 100;
    private static final ZoneId VIEW_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final BookRepository bookRepository;
    private final CategoryRepository categoryRepository;
    private final ChapterRepository chapterRepository;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    public PublicBookService(
        BookRepository bookRepository,
        CategoryRepository categoryRepository,
        ChapterRepository chapterRepository,
        NamedParameterJdbcTemplate jdbcTemplate
    ) {
        this.bookRepository = bookRepository;
        this.categoryRepository = categoryRepository;
        this.chapterRepository = chapterRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public ApiResponse<List<PublicBookSummaryDto>> listPublicBooks(
        String q,
        String categorySlug,
        String sortRaw,
        String period,
        int page,
        int pageSize
    ) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (q != null && q.length() > MAX_Q_LENGTH) {
            errors.put("q", List.of("Từ khóa tìm kiếm không được vượt quá " + MAX_Q_LENGTH + " ký tự."));
        }
        String sort = (sortRaw == null || sortRaw.isBlank()) ? "latest" : sortRaw.trim().toLowerCase(Locale.ROOT);
        if (!List.of("latest", "featured", "views", "rating", "chapters").contains(sort)) {
            errors.put("sort", List.of("Kiểu sắp xếp không hợp lệ."));
        }
        if (!List.of("day", "week", "all").contains(period)) {
            errors.put("period", List.of("Khoảng thời gian không hợp lệ (day, week hoặc all)."));
        }
        if (page < 1 || page > MAX_PAGE) {
            errors.put("page", List.of("Số trang phải nằm trong khoảng 1 đến " + MAX_PAGE + "."));
        }
        if (pageSize < 1 || pageSize > MAX_BOOKS_PAGE_SIZE) {
            errors.put("pageSize", List.of("Kích thước trang phải nằm trong khoảng 1 đến " + MAX_BOOKS_PAGE_SIZE + "."));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Tham số tìm kiếm không hợp lệ.", errors);
        }

        String normalizedCategory = (categorySlug == null || categorySlug.isBlank())
            ? null
            : categorySlug.trim().toLowerCase(Locale.ROOT);
        if (normalizedCategory != null && !categoryRepository.existsBySlug(normalizedCategory)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Thể loại lọc không tồn tại.");
        }

        StringBuilder where = new StringBuilder(" WHERE b.publish_status = 'published'");
        MapSqlParameterSource params = new MapSqlParameterSource();

        if (q != null && !q.isBlank()) {
            String normalizedQ = TextNormalizer.normalizeSearch(q);
            if (!normalizedQ.isEmpty()) {
                where.append(" AND b.search_text LIKE :qPattern ESCAPE '\\'");
                params.addValue("qPattern", "%" + escapeLike(normalizedQ) + "%");
            }
        }
        if (normalizedCategory != null) {
            where.append("""
                 AND EXISTS (
                    SELECT 1 FROM book_categories bc
                    JOIN categories c ON c.id = bc.category_id
                    WHERE bc.book_id = b.id AND c.slug = :categorySlug
                )""");
            params.addValue("categorySlug", normalizedCategory);
        }

        Long totalBoxed = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM books b" + where,
            params,
            Long.class
        );
        long totalItems = totalBoxed == null ? 0L : totalBoxed;
        ApiResponse.PaginationMeta pagination = ApiResponse.PaginationMeta.from(page, pageSize, totalItems);

        if (page > 1 && (totalItems == 0 || page > pagination.totalPages())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAGE_NOT_FOUND", "Trang yêu cầu không tồn tại.");
        }
        if (totalItems == 0) {
            return ApiResponse.of(List.of(), pagination);
        }

        long offset = (long) (page - 1) * (long) pageSize;
        params.addValue("limit", pageSize);
        params.addValue("offset", offset);

        String source = " FROM books b";
        String selectedViews = "CAST(NULL AS bigint) AS view_count";
        String order = "b.latest_chapter_at DESC NULLS LAST, b.id ASC";
        if (sort.equals("featured") || sort.equals("views")) {
            String viewDates = "";
            if (sort.equals("views") && !period.equals("all")) {
                LocalDate today = LocalDate.now(VIEW_ZONE);
                LocalDate firstDate = period.equals("day") ? today : today.minusDays(6);
                viewDates = " WHERE view_date BETWEEN :firstDate AND :today ";
                params.addValue("firstDate", firstDate).addValue("today", today);
            }
            source += " LEFT JOIN (SELECT book_id, CAST(SUM(view_count) AS bigint) AS view_count"
                + " FROM book_daily_views" + viewDates
                + " GROUP BY book_id) views ON views.book_id = b.id";
            selectedViews = "COALESCE(views.view_count, 0) AS view_count";
            order = "view_count DESC, " + order;
        } else if (sort.equals("rating")) {
            source += """
                 LEFT JOIN (
                    SELECT book_id, AVG(score) AS average, COUNT(*) AS rating_count
                    FROM feedback_ratings WHERE chapter_id IS NULL GROUP BY book_id
                 ) ratings ON ratings.book_id = b.id
                """;
            order = "ratings.average DESC NULLS LAST, ratings.rating_count DESC NULLS LAST, " + order;
        } else if (sort.equals("chapters")) {
            source += """
                 LEFT JOIN (
                    SELECT book_id, COUNT(*) AS chapter_count
                    FROM chapters WHERE publish_status = 'published' GROUP BY book_id
                 ) counts ON counts.book_id = b.id
                """;
            order = "COALESCE(counts.chapter_count, 0) DESC, " + order;
        }

        List<CatalogRow> pageRows = jdbcTemplate.query(
            "SELECT b.id, " + selectedViews + source + where
                + " ORDER BY " + order + " LIMIT :limit OFFSET :offset",
            params,
            (rs, rowNum) -> new CatalogRow(rs.getObject("id", UUID.class), rs.getObject("view_count", Long.class))
        );
        return ApiResponse.of(catalogSummaries(pageRows), pagination);
    }

    public List<PublicBookSummaryDto> recommendations(String slug) {
        Book source = findPublishedBookOrThrow(slug);
        MapSqlParameterSource params = new MapSqlParameterSource("bookId", source.getId())
            .addValue("author", source.getAuthorName());
        List<CatalogRow> matches = jdbcTemplate.query("""
            SELECT b.id
            FROM books b
            LEFT JOIN (
                SELECT other.book_id, COUNT(*) AS shared_categories
                FROM book_categories original
                JOIN book_categories other ON other.category_id = original.category_id
                WHERE original.book_id = :bookId
                GROUP BY other.book_id
            ) matches ON matches.book_id = b.id
            WHERE b.publish_status = 'published' AND b.id <> :bookId
              AND (matches.shared_categories IS NOT NULL OR (LOWER(b.author_name) = LOWER(:author)
                   AND LOWER(b.author_name) <> 'khuyết danh'))
            ORDER BY (LOWER(b.author_name) = LOWER(:author) AND LOWER(b.author_name) <> 'khuyết danh') DESC,
                matches.shared_categories DESC NULLS LAST, b.latest_chapter_at DESC NULLS LAST, b.id
            LIMIT 6
            """, params, (rs, row) -> new CatalogRow(rs.getObject("id", UUID.class), null));
        return catalogSummaries(matches);
    }

    private List<PublicBookSummaryDto> catalogSummaries(List<CatalogRow> pageRows) {
        if (pageRows.isEmpty()) return List.of();
        List<UUID> bookIds = pageRows.stream().map(CatalogRow::id).toList();

        Map<UUID, Book> booksById = new HashMap<>();
        for (Book b : bookRepository.findAllWithCategoriesByIdIn(bookIds)) {
            booksById.put(b.getId(), b);
        }

        Map<UUID, Long> pubCounts = new HashMap<>();
        for (ChapterRepository.BookChapterCountRow row : chapterRepository.findChapterCountsByBookIds(bookIds)) {
            pubCounts.put(row.getBookId(), row.getPublishedCount());
        }

        List<PublicBookSummaryDto> items = new ArrayList<>(bookIds.size());
        for (CatalogRow row : pageRows) {
            Book book = booksById.get(row.id());
            if (book != null) {
                items.add(PublicBookSummaryDto.from(book, pubCounts.getOrDefault(row.id(), 0L), row.viewCount()));
            }
        }
        return List.copyOf(items);
    }

    @Transactional
    public void recordBookView(String bookSlug) {
        int changed = jdbcTemplate.update(
            """
            INSERT INTO book_daily_views (book_id, view_date, view_count)
            SELECT id, :viewDate, 1
            FROM books
            WHERE slug = :slug AND publish_status = 'published'
            ON CONFLICT (book_id, view_date)
            DO UPDATE SET view_count = book_daily_views.view_count + 1
            """,
            new MapSqlParameterSource()
                .addValue("slug", bookSlug.trim().toLowerCase(Locale.ROOT))
                .addValue("viewDate", LocalDate.now(VIEW_ZONE))
        );
        if (changed == 0) {
            throw bookNotFound();
        }
    }

    private record CatalogRow(UUID id, Long viewCount) {}

    public PublicBookDetailDto getPublicBookBySlug(String bookSlug) {
        Book book = findPublishedBookOrThrow(bookSlug);
        book.getCategories().size();

        long pubCount = chapterRepository.countByBookIdAndPublishStatus(book.getId(), PublishStatus.PUBLISHED);
        List<String> firstSlugs = jdbcTemplate.query(
            """
            SELECT chapter_slug FROM chapters
            WHERE book_id = :bookId AND publish_status = 'published'
            ORDER BY chapter_number ASC, id ASC
            LIMIT 1
            """,
            new MapSqlParameterSource("bookId", book.getId()),
            (rs, rowNum) -> rs.getString(1)
        );
        String firstChapterSlug = firstSlugs.isEmpty() ? null : firstSlugs.get(0);
        return PublicBookDetailDto.from(book, pubCount, firstChapterSlug);
    }

    public ApiResponse<List<PublicChapterItemDto>> listPublicChapters(String bookSlug, int page, int pageSize) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (page < 1 || page > MAX_PAGE) {
            errors.put("page", List.of("Số trang phải nằm trong khoảng 1 đến " + MAX_PAGE + "."));
        }
        if (pageSize < 1 || pageSize > MAX_CHAPTERS_PAGE_SIZE) {
            errors.put("pageSize", List.of("Kích thước trang mục lục phải nằm trong khoảng 1 đến " + MAX_CHAPTERS_PAGE_SIZE + "."));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Tham số phân trang mục lục không hợp lệ.", errors);
        }

        Book book = findPublishedBookOrThrow(bookSlug);
        long totalItems = chapterRepository.countByBookIdAndPublishStatus(book.getId(), PublishStatus.PUBLISHED);
        ApiResponse.PaginationMeta pagination = ApiResponse.PaginationMeta.from(page, pageSize, totalItems);

        if (page > 1 && (totalItems == 0 || page > pagination.totalPages())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PAGE_NOT_FOUND", "Trang mục lục yêu cầu không tồn tại.");
        }
        if (totalItems == 0) {
            return ApiResponse.of(List.of(), pagination);
        }

        long offset = (long) (page - 1) * (long) pageSize;
        MapSqlParameterSource params = new MapSqlParameterSource()
            .addValue("bookId", book.getId())
            .addValue("limit", pageSize)
            .addValue("offset", offset);

        List<PublicChapterItemDto> items = jdbcTemplate.query(
            """
            SELECT id, chapter_number, chapter_slug, title, first_published_at
            FROM chapters
            WHERE book_id = :bookId AND publish_status = 'published'
            ORDER BY chapter_number ASC, id ASC
            LIMIT :limit OFFSET :offset
            """,
            params,
            (rs, rowNum) -> {
                Timestamp ts = rs.getTimestamp("first_published_at");
                Instant firstPub = ts == null ? null : ts.toInstant();
                return new PublicChapterItemDto(
                    rs.getObject("id", UUID.class),
                    rs.getInt("chapter_number"),
                    rs.getString("chapter_slug"),
                    rs.getString("title"),
                    firstPub
                );
            }
        );
        return ApiResponse.of(items, pagination);
    }

    /**
     * Slice 07 — Public Chapter Reading (FR-02, BR-01, BR-09, BR-10, BR-11, BR-23):
     * Strictly requires BOTH book and chapter to be PUBLISHED (else 404).
     * Previous/Next & TOC navigation include ONLY PUBLISHED chapters ordered by chapter_number ASC.
     */
    public PublicChapterReadDto getPublicChapter(String bookSlug, String chapterSlug) {
        Book book = findPublishedBookOrThrow(bookSlug);
        if (chapterSlug == null || chapterSlug.isBlank()) {
            throw chapterNotFound();
        }
        Chapter chapter = chapterRepository
            .findByBookIdAndChapterSlugAndPublishStatus(
                book.getId(),
                chapterSlug.trim().toLowerCase(Locale.ROOT),
                PublishStatus.PUBLISHED
            )
            .orElseThrow(this::chapterNotFound);

        List<PublicChapterNavDto> toc = jdbcTemplate.query(
            """
            SELECT chapter_number, chapter_slug, title
            FROM chapters
            WHERE book_id = :bookId AND publish_status = 'published'
            ORDER BY chapter_number ASC, id ASC
            """,
            new MapSqlParameterSource("bookId", book.getId()),
            (rs, rowNum) -> new PublicChapterNavDto(
                rs.getInt("chapter_number"),
                rs.getString("chapter_slug"),
                rs.getString("title")
            )
        );

        PublicChapterNavDto prev = null;
        PublicChapterNavDto next = null;
        for (int i = 0; i < toc.size(); i++) {
            if (toc.get(i).chapterSlug().equals(chapter.getChapterSlug())) {
                if (i > 0) prev = toc.get(i - 1);
                if (i + 1 < toc.size()) next = toc.get(i + 1);
                break;
            }
        }

        return new PublicChapterReadDto(
            chapter.getId(),
            book.getId(),
            book.getTitle(),
            book.getSlug(),
            book.getAuthorName(),
            book.getLanguage().getDbValue(),
            chapter.getChapterNumber(),
            chapter.getChapterSlug(),
            chapter.getTitle(),
            chapter.getContent(),
            chapter.getFirstPublishedAt(),
            prev,
            next,
            toc
        );
    }

    Book findPublishedBookOrThrow(String bookSlug) {
        if (bookSlug == null || bookSlug.isBlank()) {
            throw bookNotFound();
        }
        Book book = bookRepository.findBySlug(bookSlug.trim().toLowerCase(Locale.ROOT))
            .orElseThrow(this::bookNotFound);
        if (book.getPublishStatus() != PublishStatus.PUBLISHED) {
            throw bookNotFound();
        }
        return book;
    }

    private String escapeLike(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
    }

    private ApiException bookNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách hoặc sách không còn công khai.");
    }

    private ApiException chapterNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "CHAPTER_NOT_FOUND", "Không tìm thấy chương hoặc chương không còn công khai.");
    }
}
