package com.library.book;

import com.library.book.BookDtos.AdminBookDetailDto;
import com.library.book.BookDtos.AdminBookSummaryDto;
import com.library.book.BookDtos.CreateBookRequest;
import com.library.book.BookDtos.UpdateBookCoverUrlRequest;
import com.library.book.BookDtos.UpdateBookRequest;
import com.library.book.BookDtos.UpdateBookStatusRequest;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.ChapterRepository;
import com.library.common.TextNormalizer;
import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import com.library.common.enums.ReadingStatus;
import com.library.media.CoverImageProcessor;
import com.library.media.CoverStorage;
import com.library.security.DatabaseRateLimiter;
import java.net.URI;
import java.net.URISyntaxException;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BookService {

    private static final int MAX_TITLE_LENGTH = 255;
    private static final int MAX_SLUG_LENGTH = 280;
    private static final int MAX_AUTHOR_LENGTH = 150;
    private static final int MAX_DESCRIPTION_LENGTH = 5000;
    private static final int MAX_NOTE_LENGTH = 1000;
    private static final int MAX_COVER_URL_LENGTH = 2048;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_AUTO_SLUG_RETRIES = 15;
    private static final int COVER_UPLOAD_RATE_LIMIT = 10;
    private static final Duration COVER_UPLOAD_WINDOW = Duration.ofMinutes(1);
    private static final Pattern VALID_SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    private final BookRepository bookRepository;
    private final CategoryRepository categoryRepository;
    private final ChapterRepository chapterRepository;
    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final CoverImageProcessor coverImageProcessor;
    private final CoverStorage coverStorage;
    private final DatabaseRateLimiter rateLimiter;
    private final TransactionTemplate requiresNewTx;

    public BookService(
        BookRepository bookRepository,
        CategoryRepository categoryRepository,
        ChapterRepository chapterRepository,
        NamedParameterJdbcTemplate jdbcTemplate,
        CoverImageProcessor coverImageProcessor,
        CoverStorage coverStorage,
        DatabaseRateLimiter rateLimiter,
        PlatformTransactionManager transactionManager
    ) {
        this.bookRepository = bookRepository;
        this.categoryRepository = categoryRepository;
        this.chapterRepository = chapterRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.coverImageProcessor = coverImageProcessor;
        this.coverStorage = coverStorage;
        this.rateLimiter = rateLimiter;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(readOnly = true)
    public ApiResponse<List<AdminBookSummaryDto>> listAdminBooks(
        String q,
        String categorySlug,
        String publishStatusRaw,
        String readingStatusRaw,
        Boolean featured,
        int page,
        int pageSize
    ) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (page < 1 || page > MAX_PAGE) {
            errors.put("page", List.of("Số trang phải nằm trong khoảng 1 đến " + MAX_PAGE + "."));
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            errors.put("pageSize", List.of("Kích thước trang phải nằm trong khoảng 1 đến " + MAX_PAGE_SIZE + "."));
        }

        PublishStatus publishStatus = null;
        if (publishStatusRaw != null && !publishStatusRaw.isBlank()) {
            try {
                publishStatus = PublishStatus.fromDbValue(publishStatusRaw.trim().toLowerCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                errors.put("publishStatus", List.of("Trạng thái xuất bản không hợp lệ (draft, published, hidden)."));
            }
        }

        ReadingStatus readingStatus = null;
        if (readingStatusRaw != null && !readingStatusRaw.isBlank()) {
            try {
                readingStatus = ReadingStatus.fromDbValue(readingStatusRaw.trim().toLowerCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                errors.put("readingStatus", List.of("Tiến độ nội dung không hợp lệ (ongoing, completed, hiatus)."));
            }
        }

        if (!errors.isEmpty()) {
            throw validationError("Tham số lọc danh sách sách không hợp lệ.", errors);
        }

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        MapSqlParameterSource params = new MapSqlParameterSource();

        if (q != null && !q.isBlank()) {
            String normalizedQ = TextNormalizer.normalizeSearch(q);
            if (!normalizedQ.isEmpty()) {
                where.append(" AND b.search_text LIKE :qPattern ESCAPE '\\'");
                params.addValue("qPattern", "%" + escapeLike(normalizedQ) + "%");
            }
        }
        if (categorySlug != null && !categorySlug.isBlank()) {
            where.append("""
                 AND EXISTS (
                    SELECT 1 FROM book_categories bc
                    JOIN categories c ON c.id = bc.category_id
                    WHERE bc.book_id = b.id AND c.slug = :categorySlug
                )""");
            params.addValue("categorySlug", categorySlug.trim().toLowerCase(Locale.ROOT));
        }
        if (publishStatus != null) {
            where.append(" AND b.publish_status = :publishStatus");
            params.addValue("publishStatus", publishStatus.getDbValue());
        }
        if (readingStatus != null) {
            where.append(" AND b.reading_status = :readingStatus");
            params.addValue("readingStatus", readingStatus.getDbValue());
        }
        if (featured != null) {
            where.append(" AND b.is_featured = :featured");
            params.addValue("featured", featured);
        }

        Long totalItemsBoxed = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM books b" + where,
            params,
            Long.class
        );
        long totalItems = totalItemsBoxed == null ? 0L : totalItemsBoxed;
        ApiResponse.PaginationMeta pagination = ApiResponse.PaginationMeta.from(page, pageSize, totalItems);

        long offset = (long) (page - 1) * (long) pageSize;
        if (totalItems == 0 || offset >= totalItems) {
            return ApiResponse.of(List.of(), pagination);
        }

        params.addValue("limit", pageSize);
        params.addValue("offset", offset);

        List<UUID> bookIds = jdbcTemplate.query(
            "SELECT b.id FROM books b" + where + " ORDER BY b.updated_at DESC, b.id ASC LIMIT :limit OFFSET :offset",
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

        Map<UUID, ChapterRepository.BookChapterCountRow> countsByBook = new HashMap<>();
        for (ChapterRepository.BookChapterCountRow row : chapterRepository.findChapterCountsByBookIds(bookIds)) {
            countsByBook.put(row.getBookId(), row);
        }

        List<AdminBookSummaryDto> items = new ArrayList<>(bookIds.size());
        for (UUID id : bookIds) {
            Book b = booksById.get(id);
            if (b == null) continue;
            ChapterRepository.BookChapterCountRow cnt = countsByBook.get(id);
            long totalCh = cnt == null ? 0L : cnt.getTotalCount();
            long pubCh = cnt == null ? 0L : cnt.getPublishedCount();
            items.add(AdminBookSummaryDto.from(b, totalCh, pubCh));
        }

        return ApiResponse.of(items, pagination);
    }

    @Transactional(readOnly = true)
    public AdminBookDetailDto getAdminBook(UUID id) {
        Book book = bookRepository.findByIdWithCategories(id)
            .orElseThrow(this::notFound);
        return toDetailDto(book);
    }

    /**
     * Intentionally non-transactional at outer boundary so concurrent auto-slug collisions
     * retry cleanly in independent REQUIRES_NEW PostgreSQL transactions.
     * New books always start as DRAFT (BR-07).
     */
    public AdminBookDetailDto createBook(CreateBookRequest request) {
        return createBook(request, null);
    }

    AdminBookDetailDto createBook(CreateBookRequest request, Consumer<UUID> afterCreate) {
        Map<String, List<String>> errors = new LinkedHashMap<>();

        String title = normalizeNfcTrim(request.title());
        validateTitle(title, errors);

        String authorName = normalizeAuthorName(request.authorName(), errors);
        BookLanguage language = parseLanguage(request.language(), errors);

        String description = normalizeNfcTrim(request.description());
        validateDescription(description, errors);

        ReadingStatus readingStatus = request.readingStatus() == null || request.readingStatus().isBlank()
            ? ReadingStatus.ONGOING
            : parseReadingStatus(request.readingStatus(), errors);

        boolean featured = Boolean.TRUE.equals(request.featured());
        String sourceNote = normalizeOptionalNote(request.sourceNote(), "sourceNote", "Ghi chú nguồn", errors);
        String licenseInfo = normalizeOptionalNote(request.licenseInfo(), "licenseInfo", "Thông tin giấy phép", errors);

        String coverImageUrl = null;
        if (request.coverImageUrl() != null && !request.coverImageUrl().isBlank()) {
            coverImageUrl = validateHttpsCoverUrl(request.coverImageUrl(), errors);
        }

        Set<UUID> requestedCategoryIds = sanitizeCategoryIds(request.categoryIds(), errors);

        String rawSlug = request.slug() == null ? "" : normalizeNfcTrim(request.slug());
        boolean autoSlug = rawSlug.isEmpty();
        String baseOrExplicitSlug;
        if (autoSlug) {
            baseOrExplicitSlug = TextNormalizer.toSlug(title);
            if (baseOrExplicitSlug.isEmpty()) {
                errors.put("slug", List.of("Không thể tự tạo slug từ tên sách này. Vui lòng nhập slug hợp lệ."));
            }
        } else {
            baseOrExplicitSlug = rawSlug.toLowerCase(Locale.ROOT);
            validateExplicitSlug(baseOrExplicitSlug, errors);
        }

        if (!errors.isEmpty()) {
            throw validationError("Dữ liệu sách không hợp lệ.", errors);
        }

        if (!autoSlug) {
            return createSingleAttempt(
                title, baseOrExplicitSlug, authorName, language, description,
                requestedCategoryIds, readingStatus, featured, sourceNote, licenseInfo, coverImageUrl, false, afterCreate
            );
        }

        for (int attempt = 0; attempt < MAX_AUTO_SLUG_RETRIES; attempt++) {
            try {
                return createSingleAttempt(
                    title, baseOrExplicitSlug, authorName, language, description,
                    requestedCategoryIds, readingStatus, featured, sourceNote, licenseInfo, coverImageUrl, true, afterCreate
                );
            } catch (AutoSlugCollisionException ignored) {
                // Another concurrent request claimed this slug suffix; retry in a fresh transaction
            }
        }
        throw new ApiException(
            HttpStatus.CONFLICT,
            "BOOK_SLUG_CONFLICT",
            "Không thể tạo slug duy nhất cho cuốn sách này. Vui lòng thử lại."
        );
    }

    /**
     * True partial PATCH for book metadata.
     * Never modifies publishStatus (use PATCH /status) or latestChapterAt (BR-19).
     * Preserves existing slug unless Admin explicitly provides a non-blank slug (§2.3.1).
     */
    @Transactional
    public AdminBookDetailDto updateBook(UUID id, UpdateBookRequest request) {
        Book book = bookRepository.findByIdForUpdate(id)
            .orElseThrow(this::notFound);

        Map<String, List<String>> errors = new LinkedHashMap<>();

        String targetTitle = book.getTitle();
        if (request.isTitlePresent()) {
            targetTitle = normalizeNfcTrim(request.getTitle());
            validateTitle(targetTitle, errors);
        }

        String targetSlug = book.getSlug();
        if (request.isSlugPresent()) {
            String rawSlug = request.getSlug() == null ? "" : normalizeNfcTrim(request.getSlug());
            if (!rawSlug.isEmpty()) {
                targetSlug = rawSlug.toLowerCase(Locale.ROOT);
                validateExplicitSlug(targetSlug, errors);
            }
        }

        String targetAuthor = book.getAuthorName();
        if (request.isAuthorNamePresent()) {
            targetAuthor = normalizeAuthorName(request.getAuthorName(), errors);
        }

        BookLanguage targetLanguage = book.getLanguage();
        if (request.isLanguagePresent()) {
            targetLanguage = parseLanguage(request.getLanguage(), errors);
        }

        String targetDescription = book.getDescription();
        if (request.isDescriptionPresent()) {
            targetDescription = normalizeNfcTrim(request.getDescription());
            validateDescription(targetDescription, errors);
        }

        ReadingStatus targetReadingStatus = book.getReadingStatus();
        if (request.isReadingStatusPresent()) {
            targetReadingStatus = parseReadingStatus(request.getReadingStatus(), errors);
        }

        boolean targetFeatured = book.isFeatured();
        if (request.isFeaturedPresent()) {
            if (request.getFeatured() == null) {
                errors.put("featured", List.of("Giá trị nổi bật không hợp lệ."));
            } else {
                targetFeatured = request.getFeatured();
            }
        }

        String targetSourceNote = book.getSourceNote();
        if (request.isSourceNotePresent()) {
            targetSourceNote = normalizeOptionalNote(request.getSourceNote(), "sourceNote", "Ghi chú nguồn", errors);
        }

        String targetLicenseInfo = book.getLicenseInfo();
        if (request.isLicenseInfoPresent()) {
            targetLicenseInfo = normalizeOptionalNote(request.getLicenseInfo(), "licenseInfo", "Thông tin giấy phép", errors);
        }

        Set<Category> resolvedCategories = null;
        if (request.isCategoryIdsPresent()) {
            Set<UUID> requestedIds = sanitizeCategoryIds(request.getCategoryIds(), errors);
            if (!requestedIds.isEmpty()) {
                resolvedCategories = resolveCategoriesOrAddError(requestedIds, errors);
            }
        }

        if (!errors.isEmpty()) {
            throw validationError("Dữ liệu cập nhật sách không hợp lệ.", errors);
        }

        if (!targetSlug.equals(book.getSlug()) && bookRepository.existsBySlugAndIdNot(targetSlug, id)) {
            throw slugConflict();
        }

        book.setTitle(targetTitle);
        book.setSlug(targetSlug);
        book.setAuthorName(targetAuthor);
        book.setLanguage(targetLanguage);
        book.setDescription(targetDescription);
        book.setReadingStatus(targetReadingStatus);
        book.setFeatured(targetFeatured);
        book.setSourceNote(targetSourceNote);
        book.setLicenseInfo(targetLicenseInfo);
        if (resolvedCategories != null) {
            book.getCategories().clear();
            book.getCategories().addAll(resolvedCategories);
        } else {
            // Initialize LAZY collection within transaction before building response DTO
            book.getCategories().size();
        }

        try {
            Book saved = bookRepository.saveAndFlush(book);
            return toDetailDto(saved);
        } catch (DataIntegrityViolationException ex) {
            if (isSlugConstraintViolation(ex)) {
                throw slugConflict();
            }
            throw ex;
        }
    }

    /**
     * BR-23: Enforces book publish matrix under PESSIMISTIC_WRITE lock.
     * Publishing a book requires valid metadata + >= 1 category + >= 1 PUBLISHED chapter.
     */
    @Transactional
    public AdminBookDetailDto updatePublishStatus(UUID id, UpdateBookStatusRequest request) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        PublishStatus target = null;
        if (request == null || request.publishStatus() == null || request.publishStatus().isBlank()) {
            errors.put("publishStatus", List.of("Trạng thái xuất bản không được để trống."));
        } else {
            try {
                target = PublishStatus.fromDbValue(request.publishStatus().trim().toLowerCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                errors.put("publishStatus", List.of("Trạng thái xuất bản không hợp lệ (draft, published, hidden)."));
            }
        }
        if (!errors.isEmpty()) {
            throw validationError("Trạng thái xuất bản không hợp lệ.", errors);
        }

        Book book = bookRepository.findByIdForUpdate(id)
            .orElseThrow(this::notFound);
        book.getCategories().size();

        if (target == PublishStatus.PUBLISHED) {
            if (book.getTitle() == null || book.getTitle().isBlank()
                || book.getDescription() == null || book.getDescription().isBlank()
                || book.getCategories().isEmpty()) {
                throw new ApiException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "BOOK_INCOMPLETE_FOR_PUBLISH",
                    "Sách cần có đầy đủ tên, mô tả và ít nhất 1 thể loại trước khi công bố."
                );
            }
            long publishedChapters = chapterRepository.countByBookIdAndPublishStatus(id, PublishStatus.PUBLISHED);
            if (publishedChapters < 1) {
                throw new ApiException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "BOOK_PUBLISH_REQUIRES_CHAPTER",
                    "Không thể công bố sách khi chưa có ít nhất 1 chương đã công bố (BR-23)."
                );
            }
            Instant latest = chapterRepository.findMaxFirstPublishedAt(id, PublishStatus.PUBLISHED).orElse(null);
            book.setLatestChapterAt(latest);
        }

        book.setPublishStatus(target);
        Book saved = bookRepository.saveAndFlush(book);
        return toDetailDto(saved);
    }

    /**
     * BR-16: Hard delete book (DB cascades chapters, book_categories, bookmarks, reading_histories).
     * Deletes the stored cover file ONLY AFTER the database transaction commits cleanly.
     */
    public void deleteBook(UUID id) {
        String oldStorageKey = requiresNewTx.execute(status -> {
            Book book = bookRepository.findByIdForUpdate(id)
                .orElseThrow(this::notFound);
            String key = book.getCoverStorageKey();
            bookRepository.delete(book);
            bookRepository.flush();
            return key;
        });

        if (oldStorageKey != null && !oldStorageKey.isBlank()) {
            coverStorage.deleteQuietly(oldStorageKey);
        }
    }

    /**
     * FR-11 / Architecture v1.3 §5.2: Upload & sanitize book cover image.
     * Safe lifecycle: rate limit -> verify book exists -> decode & re-encode -> store new file ->
     * commit DB update -> delete old file (or delete new file if DB commit fails).
     */
    public AdminBookDetailDto uploadBookCover(UUID bookId, MultipartFile file, UUID adminId, String clientIp) {
        rateLimiter.consumeOrThrow(
            "upload_cover",
            adminId + ":" + clientIp,
            COVER_UPLOAD_RATE_LIMIT,
            COVER_UPLOAD_WINDOW
        );

        if (!bookRepository.existsById(bookId)) {
            throw notFound();
        }

        CoverImageProcessor.ProcessedImage processed = coverImageProcessor.process(file);
        CoverStorage.StoredCover stored = coverStorage.store(
            processed.bytes(),
            processed.contentType(),
            processed.extension()
        );

        CoverUpdateResult result;
        try {
            result = requiresNewTx.execute(status -> {
                Book book = bookRepository.findByIdForUpdate(bookId)
                    .orElseThrow(this::notFound);
                book.getCategories().size();
                String previousKey = book.getCoverStorageKey();
                book.setCoverImageUrl(stored.publicUrl());
                book.setCoverStorageKey(stored.storageKey());
                Book saved = bookRepository.saveAndFlush(book);
                return new CoverUpdateResult(toDetailDto(saved), previousKey);
            });
        } catch (RuntimeException ex) {
            coverStorage.deleteQuietly(stored.storageKey());
            throw ex;
        }

        if (result == null) {
            coverStorage.deleteQuietly(stored.storageKey());
            throw new IllegalStateException("Cover update transaction returned null");
        }

        if (result.previousStorageKey() != null
            && !result.previousStorageKey().isBlank()
            && !result.previousStorageKey().equals(stored.storageKey())) {
            coverStorage.deleteQuietly(result.previousStorageKey());
        }

        return result.book();
    }

    /**
     * FR-11 / EX-19: Set client-rendered external HTTPS cover URL (server NEVER fetches URL).
     * Deletes any previously uploaded managed cover after DB commit.
     */
    public AdminBookDetailDto setBookCoverUrl(UUID bookId, UpdateBookCoverUrlRequest request) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        String normalizedUrl = validateHttpsCoverUrl(request == null ? null : request.coverImageUrl(), errors);
        if (!errors.isEmpty()) {
            throw validationError("URL ảnh bìa không hợp lệ.", errors);
        }

        CoverUpdateResult result = requiresNewTx.execute(status -> {
            Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(this::notFound);
            book.getCategories().size();
            String previousKey = book.getCoverStorageKey();
            book.setCoverImageUrl(normalizedUrl);
            book.setCoverStorageKey(null);
            Book saved = bookRepository.saveAndFlush(book);
            return new CoverUpdateResult(toDetailDto(saved), previousKey);
        });

        if (result == null) {
            throw new IllegalStateException("Cover URL update transaction returned null");
        }
        if (result.previousStorageKey() != null && !result.previousStorageKey().isBlank()) {
            coverStorage.deleteQuietly(result.previousStorageKey());
        }
        return result.book();
    }

    /**
     * Removes book cover so the UI reverts to the 2:3 Literary Fallback Cover.
     * Deletes any managed stored cover file after DB commit.
     */
    public void removeBookCover(UUID bookId) {
        String previousKey = requiresNewTx.execute(status -> {
            Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(this::notFound);
            String key = book.getCoverStorageKey();
            book.setCoverImageUrl(null);
            book.setCoverStorageKey(null);
            bookRepository.saveAndFlush(book);
            return key;
        });

        if (previousKey != null && !previousKey.isBlank()) {
            coverStorage.deleteQuietly(previousKey);
        }
    }

    private AdminBookDetailDto createSingleAttempt(
        String title,
        String baseOrExplicitSlug,
        String authorName,
        BookLanguage language,
        String description,
        Set<UUID> categoryIds,
        ReadingStatus readingStatus,
        boolean featured,
        String sourceNote,
        String licenseInfo,
        String coverImageUrl,
        boolean autoSlug,
        Consumer<UUID> afterCreate
    ) {
        try {
            AdminBookDetailDto created = requiresNewTx.execute(status -> {
                Map<String, List<String>> txErrors = new LinkedHashMap<>();
                Set<Category> categories = resolveCategoriesOrAddError(categoryIds, txErrors);
                if (!txErrors.isEmpty()) {
                    throw validationError("Dữ liệu sách không hợp lệ.", txErrors);
                }

                String resolvedSlug = autoSlug
                    ? generateUniqueSlug(baseOrExplicitSlug)
                    : baseOrExplicitSlug;
                if (!autoSlug && bookRepository.existsBySlug(resolvedSlug)) {
                    throw slugConflict();
                }

                Book book = new Book(null, title, resolvedSlug, authorName, language, description);
                book.setCategories(categories);
                book.setReadingStatus(readingStatus);
                book.setPublishStatus(PublishStatus.DRAFT); // BR-07: always starts as draft
                book.setFeatured(featured);
                book.setSourceNote(sourceNote);
                book.setLicenseInfo(licenseInfo);
                if (coverImageUrl != null) {
                    book.setCoverImageUrl(coverImageUrl);
                    book.setCoverStorageKey(null);
                }

                Book saved = bookRepository.saveAndFlush(book);
                if (afterCreate != null) {
                    afterCreate.accept(saved.getId());
                    return toDetailDto(saved);
                }
                return AdminBookDetailDto.from(saved, 0L, 0L);
            });
            if (created == null) {
                throw new IllegalStateException("Book creation transaction returned null");
            }
            return created;
        } catch (DataIntegrityViolationException ex) {
            if (isSlugConstraintViolation(ex)) {
                if (autoSlug) {
                    throw new AutoSlugCollisionException();
                }
                throw slugConflict();
            }
            throw ex;
        }
    }

    private String generateUniqueSlug(String baseSlug) {
        String truncatedBase = baseSlug.length() > MAX_SLUG_LENGTH
            ? baseSlug.substring(0, MAX_SLUG_LENGTH).replaceAll("-+$", "")
            : baseSlug;
        if (truncatedBase.isEmpty()) {
            truncatedBase = "sach";
        }
        String candidate = truncatedBase;
        int suffix = 2;
        while (bookRepository.existsBySlug(candidate)) {
            String suffixPart = "-" + suffix;
            int maxBaseLen = MAX_SLUG_LENGTH - suffixPart.length();
            String prefix = truncatedBase.length() > maxBaseLen
                ? truncatedBase.substring(0, maxBaseLen).replaceAll("-+$", "")
                : truncatedBase;
            candidate = prefix + suffixPart;
            suffix++;
        }
        return candidate;
    }

    private AdminBookDetailDto toDetailDto(Book book) {
        long totalChapters = chapterRepository.countByBookId(book.getId());
        long publishedChapters = chapterRepository.countByBookIdAndPublishStatus(book.getId(), PublishStatus.PUBLISHED);
        return AdminBookDetailDto.from(book, totalChapters, publishedChapters);
    }

    private Set<Category> resolveCategoriesOrAddError(Set<UUID> ids, Map<String, List<String>> errors) {
        List<Category> found = categoryRepository.findAllById(ids);
        if (found.size() != ids.size()) {
            errors.put("categoryIds", List.of("Có thể loại không tồn tại hoặc đã bị xóa."));
            return Set.of();
        }
        return new LinkedHashSet<>(found);
    }

    private Set<UUID> sanitizeCategoryIds(List<UUID> rawIds, Map<String, List<String>> errors) {
        if (rawIds == null || rawIds.isEmpty()) {
            errors.put("categoryIds", List.of("Vui lòng chọn ít nhất 1 thể loại cho sách."));
            return Set.of();
        }
        Set<UUID> unique = new LinkedHashSet<>();
        for (UUID id : rawIds) {
            if (id == null) {
                errors.put("categoryIds", List.of("Danh sách thể loại chứa mã không hợp lệ."));
                return Set.of();
            }
            unique.add(id);
        }
        return unique;
    }

    private String normalizeNfcTrim(String input) {
        if (input == null) {
            return "";
        }
        return Normalizer.normalize(input.trim(), Normalizer.Form.NFC);
    }

    private void validateTitle(String title, Map<String, List<String>> errors) {
        if (title.isEmpty()) {
            errors.put("title", List.of("Tên sách không được để trống."));
        } else if (title.length() > MAX_TITLE_LENGTH) {
            errors.put("title", List.of("Tên sách không được vượt quá " + MAX_TITLE_LENGTH + " ký tự."));
        }
    }

    private void validateExplicitSlug(String slug, Map<String, List<String>> errors) {
        if (slug.length() > MAX_SLUG_LENGTH) {
            errors.put("slug", List.of("Slug không được vượt quá " + MAX_SLUG_LENGTH + " ký tự."));
        } else if (!VALID_SLUG.matcher(slug).matches()) {
            errors.put("slug", List.of("Slug chỉ gồm chữ thường không dấu, số và dấu gạch ngang (-)."));
        }
    }

    private String normalizeAuthorName(String raw, Map<String, List<String>> errors) {
        String normalized = normalizeNfcTrim(raw);
        if (normalized.isEmpty()) {
            return "Khuyết danh"; // BR-06
        }
        if (normalized.length() > MAX_AUTHOR_LENGTH) {
            errors.put("authorName", List.of("Tên tác giả không được vượt quá " + MAX_AUTHOR_LENGTH + " ký tự."));
        }
        return normalized;
    }

    private BookLanguage parseLanguage(String raw, Map<String, List<String>> errors) {
        if (raw == null || raw.isBlank()) {
            errors.put("language", List.of("Ngôn ngữ không được để trống (vi hoặc en)."));
            return BookLanguage.VI;
        }
        try {
            return BookLanguage.fromDbValue(raw.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            errors.put("language", List.of("Ngôn ngữ chỉ hỗ trợ Tiếng Việt (vi) hoặc Tiếng Anh (en)."));
            return BookLanguage.VI;
        }
    }

    private ReadingStatus parseReadingStatus(String raw, Map<String, List<String>> errors) {
        if (raw == null || raw.isBlank()) {
            errors.put("readingStatus", List.of("Tiến độ nội dung không được để trống."));
            return ReadingStatus.ONGOING;
        }
        try {
            return ReadingStatus.fromDbValue(raw.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            errors.put("readingStatus", List.of("Tiến độ nội dung không hợp lệ (ongoing, completed, hiatus)."));
            return ReadingStatus.ONGOING;
        }
    }

    private void validateDescription(String description, Map<String, List<String>> errors) {
        if (description.isEmpty()) {
            errors.put("description", List.of("Mô tả sách không được để trống."));
        } else if (description.length() > MAX_DESCRIPTION_LENGTH) {
            errors.put("description", List.of("Mô tả sách không được vượt quá " + MAX_DESCRIPTION_LENGTH + " ký tự."));
        }
    }

    private String normalizeOptionalNote(String raw, String field, String label, Map<String, List<String>> errors) {
        if (raw == null) {
            return null;
        }
        String normalized = normalizeNfcTrim(raw);
        if (normalized.isEmpty()) {
            return null;
        }
        if (normalized.length() > MAX_NOTE_LENGTH) {
            errors.put(field, List.of(label + " không được vượt quá " + MAX_NOTE_LENGTH + " ký tự."));
        }
        return normalized;
    }

    /**
     * Strict HTTPS-only cover URL validation (EX-19, BR-20).
     * Never fetches remote hosts server-side (SSRF-safe by design).
     */
    public static String validateHttpsCoverUrl(String rawUrl, Map<String, List<String>> errors) {
        String trimmed = rawUrl == null ? "" : Normalizer.normalize(rawUrl.trim(), Normalizer.Form.NFC);
        if (trimmed.isEmpty()) {
            errors.put("coverImageUrl", List.of("URL ảnh bìa không được để trống."));
            return null;
        }
        if (trimmed.length() > MAX_COVER_URL_LENGTH) {
            errors.put("coverImageUrl", List.of("URL ảnh bìa không được vượt quá " + MAX_COVER_URL_LENGTH + " ký tự."));
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (Character.isWhitespace(ch) || Character.isISOControl(ch)) {
                errors.put("coverImageUrl", List.of("URL ảnh bìa không được chứa khoảng trắng hoặc ký tự điều khiển."));
                return null;
            }
        }
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || !"https".equalsIgnoreCase(scheme) || !trimmed.regionMatches(true, 0, "https://", 0, 8)) {
                errors.put("coverImageUrl", List.of("URL ảnh bìa bắt buộc sử dụng giao thức https:// (EX-19)."));
                return null;
            }
            if (uri.getRawUserInfo() != null) {
                errors.put("coverImageUrl", List.of("URL ảnh bìa không được chứa thông tin đăng nhập."));
                return null;
            }
            if (host == null || host.isBlank() || !host.contains(".")) {
                errors.put("coverImageUrl", List.of("URL ảnh bìa phải có tên miền công khai hợp lệ."));
                return null;
            }
            // Normalize scheme to lowercase https while preserving path/query verbatim
            if (!trimmed.startsWith("https://")) {
                return "https://" + trimmed.substring("https://".length());
            }
            return trimmed;
        } catch (URISyntaxException ex) {
            errors.put("coverImageUrl", List.of("URL ảnh bìa không đúng định dạng đường dẫn HTTPS hợp lệ."));
            return null;
        }
    }

    private String escapeLike(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
    }

    private boolean isSlugConstraintViolation(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            String msg = cursor.getMessage();
            if (msg != null && msg.toLowerCase(Locale.ROOT).contains("books_slug_key")) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách yêu cầu.");
    }

    private ApiException slugConflict() {
        return new ApiException(
            HttpStatus.CONFLICT,
            "BOOK_SLUG_CONFLICT",
            "Slug sách đã tồn tại trong hệ thống.",
            Map.of("slug", List.of("Slug sách đã tồn tại."))
        );
    }

    private ApiException validationError(String message, Map<String, List<String>> fields) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", message, fields);
    }

    private record CoverUpdateResult(AdminBookDetailDto book, String previousStorageKey) {
    }

    private static final class AutoSlugCollisionException extends RuntimeException {
    }
}
