package com.library.chapter;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.chapter.ChapterDtos.AdminChapterDetailDto;
import com.library.chapter.ChapterDtos.AdminChapterSummaryDto;
import com.library.chapter.ChapterDtos.ChapterStatusChangeDto;
import com.library.chapter.ChapterDtos.CreateChapterRequest;
import com.library.chapter.ChapterDtos.ReorderChapterRequest;
import com.library.chapter.ChapterDtos.UpdateChapterRequest;
import com.library.chapter.ChapterDtos.UpdateChapterStatusRequest;
import com.library.common.TextNormalizer;
import com.library.common.api.ApiException;
import com.library.common.enums.PublishStatus;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin Chapter CRUD, 3-step reorder, and Publishing Matrix Service (Slice 05):
 * - Every mutation acquires PESSIMISTIC_WRITE lock on parent Book (Architecture v1.3 §3.2)
 * - Enforces Plain text UTF-8 NFC/LF <= 512 KiB (BR-20)
 * - Enforces unique (book_id, chapter_number) & immutable chapter_slug on edit/reorder (BR-08, §2.3.1)
 * - Recomputes book.latest_chapter_at per BR-19 and auto-hides Published book when last published chapter disappears (BR-23)
 */
@Service
public class ChapterService {

    public static final int MAX_TITLE_LENGTH = 255;
    public static final int MAX_SLUG_LENGTH = 280;
    public static final int MAX_CONTENT_BYTES = 512 * 1024; // 512 KiB
    public static final int MAX_CHAPTER_NUMBER = Integer.MAX_VALUE - 1; // Reserve MAX_VALUE for 3-step reorder temp slot
    private static final Pattern VALID_SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    private final BookRepository bookRepository;
    private final ChapterRepository chapterRepository;
    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;

    public ChapterService(
        BookRepository bookRepository,
        ChapterRepository chapterRepository,
        JdbcTemplate jdbcTemplate,
        EntityManager entityManager
    ) {
        this.bookRepository = bookRepository;
        this.chapterRepository = chapterRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<AdminChapterSummaryDto> listAdminChapters(UUID bookId) {
        if (!bookRepository.existsById(bookId)) {
            throw bookNotFound();
        }
        return chapterRepository.findAdminSummariesByBookId(bookId).stream()
            .map(AdminChapterSummaryDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public AdminChapterDetailDto getAdminChapter(UUID bookId, UUID chapterId) {
        Chapter chapter = chapterRepository.findByIdAndBookId(chapterId, bookId)
            .orElseThrow(this::chapterNotFound);
        return AdminChapterDetailDto.from(chapter);
    }

    @Transactional
    public AdminChapterDetailDto createChapter(UUID bookId, CreateChapterRequest request) {
        Book book = bookRepository.findByIdForUpdate(bookId)
            .orElseThrow(this::bookNotFound);

        Map<String, List<String>> errors = new LinkedHashMap<>();

        String title = normalizeNfcTrim(request.title());
        validateTitle(title, errors);

        String content = normalizePlainText(request.content());
        validateContentLength(content, errors);

        int chapterNumber;
        if (request.chapterNumber() == null) {
            int maxNum = chapterRepository.findMaxChapterNumber(bookId);
            if (maxNum >= MAX_CHAPTER_NUMBER) {
                errors.put("chapterNumber", List.of("Số thứ tự chương đã đạt giới hạn tối đa (" + MAX_CHAPTER_NUMBER + ")."));
                chapterNumber = 1;
            } else {
                chapterNumber = maxNum + 1;
            }
        } else {
            chapterNumber = request.chapterNumber();
            if (chapterNumber <= 0 || chapterNumber > MAX_CHAPTER_NUMBER) {
                errors.put("chapterNumber", List.of("Số thứ tự chương phải nằm trong khoảng 1 đến " + MAX_CHAPTER_NUMBER + "."));
            }
        }

        String rawSlug = request.chapterSlug() == null ? "" : normalizeNfcTrim(request.chapterSlug());
        String resolvedSlug;
        boolean explicitSlug = !rawSlug.isEmpty();
        if (explicitSlug) {
            resolvedSlug = rawSlug.toLowerCase(Locale.ROOT);
            validateExplicitSlug(resolvedSlug, errors);
        } else {
            String titleSlug = TextNormalizer.toSlug(title);
            String baseSlug = titleSlug.isEmpty() ? ("chuong-" + chapterNumber) : titleSlug;
            resolvedSlug = generateUniqueChapterSlug(bookId, baseSlug);
        }

        if (!errors.isEmpty()) {
            throw validationError("Dữ liệu chương không hợp lệ.", errors);
        }

        if (chapterRepository.existsByBookIdAndChapterNumber(bookId, chapterNumber)) {
            throw chapterNumberConflict();
        }
        if (explicitSlug && chapterRepository.existsByBookIdAndChapterSlug(bookId, resolvedSlug)) {
            throw chapterSlugConflict();
        }

        Chapter chapter = new Chapter(null, book, chapterNumber, resolvedSlug, title, content);
        chapter.setPublishStatus(PublishStatus.DRAFT);
        chapter.setFirstPublishedAt(null);

        try {
            Chapter saved = chapterRepository.saveAndFlush(chapter);
            return AdminChapterDetailDto.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw translateChapterConflict(ex);
        }
    }

    /**
     * Partial PATCH for chapter metadata/content.
     * Preserves chapterSlug (§2.3.1), publishStatus, firstPublishedAt, and book.latestChapterAt (BR-19).
     */
    @Transactional
    public AdminChapterDetailDto updateChapter(UUID bookId, UUID chapterId, UpdateChapterRequest request) {
        bookRepository.findByIdForUpdate(bookId)
            .orElseThrow(this::bookNotFound);

        Chapter chapter = chapterRepository.findByIdAndBookId(chapterId, bookId)
            .orElseThrow(this::chapterNotFound);

        Map<String, List<String>> errors = new LinkedHashMap<>();

        String targetTitle = chapter.getTitle();
        if (request.isTitlePresent()) {
            targetTitle = normalizeNfcTrim(request.getTitle());
            validateTitle(targetTitle, errors);
        }

        String targetContent = chapter.getContent();
        if (request.isContentPresent()) {
            targetContent = normalizePlainText(request.getContent());
            validateContentLength(targetContent, errors);
            if (chapter.getPublishStatus() == PublishStatus.PUBLISHED && targetContent.isBlank()) {
                errors.put("content", List.of("Chương đã công bố không được có nội dung rỗng (BR-23)."));
            }
        }

        int targetNumber = chapter.getChapterNumber();
        if (request.isChapterNumberPresent()) {
            if (request.getChapterNumber() == null
                || request.getChapterNumber() <= 0
                || request.getChapterNumber() > MAX_CHAPTER_NUMBER) {
                errors.put("chapterNumber", List.of("Số thứ tự chương phải nằm trong khoảng 1 đến " + MAX_CHAPTER_NUMBER + "."));
            } else {
                targetNumber = request.getChapterNumber();
            }
        }

        if (!errors.isEmpty()) {
            throw validationError("Dữ liệu cập nhật chương không hợp lệ.", errors);
        }

        if (targetNumber != chapter.getChapterNumber()
            && chapterRepository.existsByBookIdAndChapterNumberAndIdNot(bookId, targetNumber, chapterId)) {
            throw chapterNumberConflict();
        }

        chapter.setTitle(targetTitle);
        chapter.setContent(targetContent);
        chapter.setChapterNumber(targetNumber);

        try {
            Chapter saved = chapterRepository.saveAndFlush(chapter);
            return AdminChapterDetailDto.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw translateChapterConflict(ex);
        }
    }

    /**
     * BR-19 & BR-23:
     * - Publishing requires non-blank title and content; sets firstPublishedAt ONLY on first publish.
     * - Always recalculates book.latestChapterAt = MAX(first_published_at) of PUBLISHED chapters.
     * - If a PUBLISHED book loses its last PUBLISHED chapter -> automatically transitions book to HIDDEN.
     */
    @Transactional
    public ChapterStatusChangeDto updateChapterStatus(
        UUID bookId,
        UUID chapterId,
        UpdateChapterStatusRequest request
    ) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        PublishStatus targetStatus = null;
        if (request == null || request.publishStatus() == null || request.publishStatus().isBlank()) {
            errors.put("publishStatus", List.of("Trạng thái xuất bản không được để trống."));
        } else {
            try {
                targetStatus = PublishStatus.fromDbValue(request.publishStatus().trim().toLowerCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                errors.put("publishStatus", List.of("Trạng thái xuất bản không hợp lệ (draft, published, hidden)."));
            }
        }
        if (!errors.isEmpty()) {
            throw validationError("Trạng thái xuất bản chương không hợp lệ.", errors);
        }

        Book book = bookRepository.findByIdForUpdate(bookId)
            .orElseThrow(this::bookNotFound);
        Chapter chapter = chapterRepository.findByIdAndBookId(chapterId, bookId)
            .orElseThrow(this::chapterNotFound);

        if (targetStatus == PublishStatus.PUBLISHED) {
            if (chapter.getTitle() == null || chapter.getTitle().isBlank()
                || chapter.getContent() == null || chapter.getContent().isBlank()) {
                throw new ApiException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "CHAPTER_CONTENT_REQUIRED",
                    "Không thể công bố chương khi thiếu tiêu đề hoặc nội dung rỗng (BR-23)."
                );
            }
            if (chapter.getFirstPublishedAt() == null) {
                chapter.setFirstPublishedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            }
        }

        chapter.setPublishStatus(targetStatus);
        Chapter savedChapter = chapterRepository.saveAndFlush(chapter);

        boolean autoHidden = syncBookAfterChapterChange(book);
        return new ChapterStatusChangeDto(
            AdminChapterDetailDto.from(savedChapter),
            book.getPublishStatus().getDbValue(),
            autoHidden,
            book.getLatestChapterAt()
        );
    }

    /**
     * Deletes a chapter under parent book PESSIMISTIC_WRITE lock.
     * PostgreSQL fk_history_chapter ON DELETE SET NULL (last_chapter_id) preserves reading_histories (BR-22).
     * Recomputes book.latestChapterAt (BR-19) and auto-hides Published book if 0 published chapters remain (BR-23).
     */
    @Transactional
    public void deleteChapter(UUID bookId, UUID chapterId) {
        Book book = bookRepository.findByIdForUpdate(bookId)
            .orElseThrow(this::bookNotFound);
        Chapter chapter = chapterRepository.findByIdAndBookId(chapterId, bookId)
            .orElseThrow(this::chapterNotFound);

        chapterRepository.delete(chapter);
        chapterRepository.flush();

        syncBookAfterChapterChange(book);
    }

    /**
     * Architecture v1.3 §3.2 — 3-step JdbcTemplate reorder (up | down):
     * Locks parent Book, swaps chapter_number using MAX+1 temp slot (preserving id & chapter_slug),
     * calls entityManager.flush() before and entityManager.clear() after direct SQL.
     */
    @Transactional
    public List<AdminChapterSummaryDto> reorderChapter(
        UUID bookId,
        UUID chapterId,
        ReorderChapterRequest request
    ) {
        String dir = request == null || request.direction() == null
            ? ""
            : request.direction().trim().toLowerCase(Locale.ROOT);
        if (!dir.equals("up") && !dir.equals("down")) {
            throw validationError(
                "Hướng sắp xếp không hợp lệ.",
                Map.of("direction", List.of("Hướng sắp xếp chỉ nhận 'up' hoặc 'down'."))
            );
        }

        bookRepository.findByIdForUpdate(bookId)
            .orElseThrow(this::bookNotFound);

        List<ChapterRepository.ChapterOrderSlot> slots = chapterRepository.findOrderSlotsByBookId(bookId);
        int targetIndex = -1;
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).getId().equals(chapterId)) {
                targetIndex = i;
                break;
            }
        }
        if (targetIndex < 0) {
            throw chapterNotFound();
        }

        int neighborIndex = dir.equals("up") ? targetIndex - 1 : targetIndex + 1;
        if (neighborIndex < 0 || neighborIndex >= slots.size()) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "REORDER_BOUNDARY",
                dir.equals("up")
                    ? "Chương này đã ở vị trí đầu tiên."
                    : "Chương này đã ở vị trí cuối cùng."
            );
        }

        int maxChapterNumber = slots.get(slots.size() - 1).getChapterNumber();
        if (maxChapterNumber == Integer.MAX_VALUE) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "REORDER_OVERFLOW",
                "Không thể đổi thứ tự vì số thứ tự chương đã chạm giới hạn tối đa."
            );
        }

        ChapterRepository.ChapterOrderSlot target = slots.get(targetIndex);
        ChapterRepository.ChapterOrderSlot neighbor = slots.get(neighborIndex);
        int targetNum = target.getChapterNumber();
        int neighborNum = neighbor.getChapterNumber();
        int tempNum = maxChapterNumber + 1;

        entityManager.flush();

        String updateSql = "UPDATE chapters SET chapter_number = ?, updated_at = NOW() WHERE id = ? AND book_id = ?";
        jdbcTemplate.update(updateSql, tempNum, target.getId(), bookId);
        jdbcTemplate.update(updateSql, targetNum, neighbor.getId(), bookId);
        jdbcTemplate.update(updateSql, neighborNum, target.getId(), bookId);

        entityManager.clear();

        return chapterRepository.findAdminSummariesByBookId(bookId).stream()
            .map(AdminChapterSummaryDto::from)
            .toList();
    }

    private boolean syncBookAfterChapterChange(Book book) {
        UUID bookId = book.getId();
        Instant latest = chapterRepository.findMaxFirstPublishedAt(bookId, PublishStatus.PUBLISHED).orElse(null);
        book.setLatestChapterAt(latest);

        boolean autoHidden = false;
        if (book.getPublishStatus() == PublishStatus.PUBLISHED) {
            long publishedCount = chapterRepository.countByBookIdAndPublishStatus(bookId, PublishStatus.PUBLISHED);
            if (publishedCount == 0) {
                book.setPublishStatus(PublishStatus.HIDDEN);
                autoHidden = true;
            }
        }
        bookRepository.saveAndFlush(book);
        return autoHidden;
    }

    private String generateUniqueChapterSlug(UUID bookId, String baseSlug) {
        String truncated = baseSlug.length() > MAX_SLUG_LENGTH
            ? baseSlug.substring(0, MAX_SLUG_LENGTH).replaceAll("-+$", "")
            : baseSlug;
        if (truncated.isEmpty()) {
            truncated = "chuong";
        }
        String candidate = truncated;
        int suffix = 2;
        while (chapterRepository.existsByBookIdAndChapterSlug(bookId, candidate)) {
            String suffixPart = "-" + suffix;
            int maxBaseLen = MAX_SLUG_LENGTH - suffixPart.length();
            String prefix = truncated.length() > maxBaseLen
                ? truncated.substring(0, maxBaseLen).replaceAll("-+$", "")
                : truncated;
            candidate = prefix + suffixPart;
            suffix++;
        }
        return candidate;
    }

    private String normalizeNfcTrim(String input) {
        if (input == null) {
            return "";
        }
        return Normalizer.normalize(input.trim(), Normalizer.Form.NFC);
    }

    /**
     * Normalizes plain text content to UTF-8 NFC and Unix LF line endings (BR-20).
     */
    public static String normalizePlainText(String input) {
        if (input == null) {
            return "";
        }
        String lf = input.replace("\r\n", "\n").replace('\r', '\n');
        return Normalizer.normalize(lf, Normalizer.Form.NFC);
    }

    private void validateTitle(String title, Map<String, List<String>> errors) {
        if (title.isEmpty()) {
            errors.put("title", List.of("Tiêu đề chương không được để trống."));
        } else if (title.length() > MAX_TITLE_LENGTH) {
            errors.put("title", List.of("Tiêu đề chương không được vượt quá " + MAX_TITLE_LENGTH + " ký tự."));
        }
    }

    private void validateExplicitSlug(String slug, Map<String, List<String>> errors) {
        if (slug.length() > MAX_SLUG_LENGTH) {
            errors.put("chapterSlug", List.of("Slug chương không được vượt quá " + MAX_SLUG_LENGTH + " ký tự."));
        } else if (!VALID_SLUG.matcher(slug).matches()) {
            errors.put("chapterSlug", List.of("Slug chương chỉ gồm chữ thường không dấu, số và dấu gạch ngang (-)."));
        }
    }

    private void validateContentLength(String content, Map<String, List<String>> errors) {
        int bytes = content.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > MAX_CONTENT_BYTES) {
            errors.put("content", List.of("Nội dung chương vượt quá giới hạn tối đa 512 KiB."));
        }
    }

    private RuntimeException translateChapterConflict(DataIntegrityViolationException ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            String msg = cursor.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("uq_chapter_book_number")) {
                    return chapterNumberConflict();
                }
                if (lower.contains("uq_chapter_book_slug")) {
                    return chapterSlugConflict();
                }
            }
            cursor = cursor.getCause();
        }
        return ex;
    }

    private ApiException bookNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "BOOK_NOT_FOUND", "Không tìm thấy sách yêu cầu.");
    }

    private ApiException chapterNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "CHAPTER_NOT_FOUND", "Không tìm thấy chương yêu cầu.");
    }

    private ApiException chapterNumberConflict() {
        return new ApiException(
            HttpStatus.CONFLICT,
            "CHAPTER_NUMBER_CONFLICT",
            "Số thứ tự chương đã tồn tại trong cuốn sách này (EX-14).",
            Map.of("chapterNumber", List.of("Số thứ tự chương đã tồn tại trong cuốn sách này."))
        );
    }

    private ApiException chapterSlugConflict() {
        return new ApiException(
            HttpStatus.CONFLICT,
            "CHAPTER_SLUG_CONFLICT",
            "Slug chương đã tồn tại trong cuốn sách này.",
            Map.of("chapterSlug", List.of("Slug chương đã tồn tại trong cuốn sách này."))
        );
    }

    private ApiException validationError(String message, Map<String, List<String>> fields) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", message, fields);
    }
}
