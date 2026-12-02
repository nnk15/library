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
        int page,
        int pageSize
    ) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (q != null && q.length() > MAX_Q_LENGTH) {
            errors.put("q", List.of("Từ khóa tìm kiếm không được vượt quá " + MAX_Q_LENGTH + " ký tự."));
        }
        String sort = (sortRaw == null || sortRaw.isBlank()) ? "latest" : sortRaw.trim().toLowerCase(Locale.ROOT);
        if (!sort.equals("latest") && !sort.equals("featured")) {
            errors.put("sort", List.of("Kiểu sắp xếp không hợp lệ (latest hoặc featured)."));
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
        if (sort.equals("featured")) {
            where.append(" AND b.is_featured = TRUE");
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

        List<UUID> bookIds = jdbcTemplate.query(
            "SELECT b.id FROM books b" + where
                + " ORDER BY b.latest_chapter_at DESC NULLS LAST, b.id ASC LIMIT :limit OFFSET :offset",
            params,
            (rs, rowNum) -> rs.getObject(1, UUID.class)
        );
        if (bookIds.isEmpty()) {
            return ApiResponse.of(List.of(), pagination);
        }

        Map<UUID, Book> booksById = new HashMap<>();
        for (Book b : bookRepository.findAllWithCategoriesByIdIn(bookIds)) {
            booksById.put(b.getId(), b);
        }

        Map<UUID, Long> pubCounts = new HashMap<>();
        for (ChapterRepository.BookChapterCountRow row : chapterRepository.findChapterCountsByBookIds(bookIds)) {
            pubCounts.put(row.getBookId(), row.getPublishedCount());
        }

        List<PublicBookSummaryDto> items = new ArrayList<>(bookIds.size());
        for (UUID id : bookIds) {
            Book b = booksById.get(id);
            if (b != null) {
                items.add(PublicBookSummaryDto.from(b, pubCounts.getOrDefault(id, 0L)));
            }
        }
        return ApiResponse.of(items, pagination);
    }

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
