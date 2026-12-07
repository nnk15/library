package com.library.account;

import com.library.account.AccountDtos.BookmarkItemDto;
import com.library.account.AccountDtos.ChangePasswordRequest;
import com.library.account.AccountDtos.HistoryItemDto;
import com.library.account.AccountDtos.ResumeReadingDto;
import com.library.auth.AuthDtos.UserDto;
import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import com.library.common.enums.PublishStatus;
import com.library.history.ReadingHistory;
import com.library.history.ReadingHistoryId;
import com.library.history.ReadingHistoryRepository;
import com.library.security.DatabaseRateLimiter;
import com.library.security.PasswordPolicyValidator;
import com.library.security.SessionRevocationService;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserStatus;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reader Personalization & Shared Profile/Password Service (Slice 08 & Slice 09):
 * - Profile displayName update (UTF-8 NFC 1..100 chars)
 * - Change password with currentPassword check, PasswordPolicyValidator, rate limit 5/15m, and BR-14 session revocation
 * - Bookmarks (BR-04 idempotent 201/200, ownership BR-17)
 * - Reading history (BR-12 unconditional upsert, rate limit 60/m, BR-22 safe resume)
 */
@Service
public class AccountService {

    static final ZoneId READER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<String> SHELVES = Set.of("reading", "want_to_read", "completed", "favorite");
    private static final int MAX_DISPLAY_NAME = 100;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int PASSWORD_CHANGE_LIMIT = 5;
    private static final Duration PASSWORD_CHANGE_WINDOW = Duration.ofMinutes(15);
    private static final int HISTORY_UPSERT_LIMIT = 60;
    private static final Duration HISTORY_UPSERT_WINDOW = Duration.ofMinutes(1);

    private final UserRepository userRepository;
    private final BookRepository bookRepository;
    private final ChapterRepository chapterRepository;
    private final ReadingHistoryRepository readingHistoryRepository;
    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyValidator passwordPolicyValidator;
    private final DatabaseRateLimiter rateLimiter;
    private final SessionRevocationService sessionRevocationService;
    private final TransactionTemplate requiresNewTx;

    public AccountService(
        UserRepository userRepository,
        BookRepository bookRepository,
        ChapterRepository chapterRepository,
        ReadingHistoryRepository readingHistoryRepository,
        NamedParameterJdbcTemplate jdbcTemplate,
        PasswordEncoder passwordEncoder,
        PasswordPolicyValidator passwordPolicyValidator,
        DatabaseRateLimiter rateLimiter,
        SessionRevocationService sessionRevocationService,
        PlatformTransactionManager transactionManager
    ) {
        this.userRepository = userRepository;
        this.bookRepository = bookRepository;
        this.chapterRepository = chapterRepository;
        this.readingHistoryRepository = readingHistoryRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicyValidator = passwordPolicyValidator;
        this.rateLimiter = rateLimiter;
        this.sessionRevocationService = sessionRevocationService;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public UserDto updateDisplayName(UUID userId, String rawDisplayName) {
        String normalized = rawDisplayName == null
            ? ""
            : Normalizer.normalize(rawDisplayName.trim(), Normalizer.Form.NFC);
        if (normalized.isEmpty() || normalized.length() > MAX_DISPLAY_NAME) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "VALIDATION_ERROR",
                "Tên hiển thị không hợp lệ.",
                Map.of("displayName", List.of("Tên hiển thị phải từ 1 đến 100 ký tự."))
            );
        }
        User user = userRepository.findByIdForUpdate(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản."));
        user.setDisplayName(normalized);
        return UserDto.from(userRepository.saveAndFlush(user));
    }

    /**
     * Non-transactional outer method:
     * 1. Rate-limits (5 attempts / 15m) in REQUIRES_NEW.
     * 2. Verifies current Argon2id hash & hashes new password outside DB tx.
     * 3. Atomically updates hash + increments auth_revision + revokes all sessions (BR-14).
     */
    public void changePassword(UUID userId, ChangePasswordRequest request, String clientIp) {
        rateLimiter.consumeOrThrow(
            "change_pw",
            userId + ":" + clientIp,
            PASSWORD_CHANGE_LIMIT,
            PASSWORD_CHANGE_WINDOW
        );

        User snapshot = userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản."));

        String verifiedHash = snapshot.getPasswordHash();
        long verifiedRevision = snapshot.getAuthRevision();

        if (!passwordEncoder.matches(request.currentPassword(), verifiedHash)) {
            throw new ApiException(
                HttpStatus.UNAUTHORIZED,
                "INVALID_CURRENT_PASSWORD",
                "Mật khẩu hiện tại không chính xác."
            );
        }

        List<String> pwErrors = passwordPolicyValidator.validate(request.newPassword(), snapshot.getEmail());
        if (request.currentPassword().equals(request.newPassword())) {
            pwErrors = new java.util.ArrayList<>(pwErrors);
            pwErrors.add("Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        if (!pwErrors.isEmpty()) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "VALIDATION_ERROR",
                "Mật khẩu mới chưa đáp ứng yêu cầu bảo mật.",
                Map.of("newPassword", pwErrors)
            );
        }

        String newHash = passwordEncoder.encode(request.newPassword());
        requiresNewTx.executeWithoutResult(status -> {
            User locked = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản."));
            if (locked.getStatus() != UserStatus.ACTIVE) {
                throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_LOCKED",
                    "Tài khoản của bạn đã bị khóa."
                );
            }
            if (!locked.getPasswordHash().equals(verifiedHash) || locked.getAuthRevision() != verifiedRevision) {
                throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_CURRENT_PASSWORD",
                    "Mật khẩu hiện tại không chính xác hoặc đã bị thay đổi bởi một yêu cầu khác."
                );
            }
            locked.setPasswordHash(newHash);
            locked.incrementAuthRevision();
            userRepository.saveAndFlush(locked);
            sessionRevocationService.scheduleSessionCleanup(userId);
        });
    }

    @Transactional(readOnly = true)
    public ApiResponse<List<BookmarkItemDto>> listBookmarks(UUID userId, int page, int pageSize, String shelf) {
        validatePagination(page, pageSize);
        if (shelf != null && !shelf.isEmpty()) validateShelf(shelf);
        String filter = shelf == null || shelf.isEmpty() ? "" : " AND bm.shelf = :shelf\n";
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId).addValue("shelf", shelf);
        Long totalBoxed = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM bookmarks bm WHERE bm.user_id = :userId" + filter,
            params,
            Long.class
        );
        long total = totalBoxed == null ? 0L : totalBoxed;
        ApiResponse.PaginationMeta pagination = ApiResponse.PaginationMeta.from(page, pageSize, total);
        long offset = (long) (page - 1) * (long) pageSize;
        if (total == 0 || offset >= total) {
            return ApiResponse.of(List.of(), pagination);
        }

        params.addValue("limit", pageSize);
        params.addValue("offset", offset);
        List<BookmarkItemDto> items = jdbcTemplate.query(
            """
            SELECT b.id, b.title, b.slug, b.author_name, b.language, b.cover_image_url,
                   b.reading_status, b.publish_status, bm.shelf, bm.created_at
            FROM bookmarks bm
            JOIN books b ON b.id = bm.book_id
            WHERE bm.user_id = :userId
            """ + filter + """
            ORDER BY bm.created_at DESC, bm.book_id ASC
            LIMIT :limit OFFSET :offset
            """,
            params,
            (rs, rowNum) -> {
                Timestamp ts = rs.getTimestamp("created_at");
                return new BookmarkItemDto(
                    rs.getObject("id", UUID.class),
                    rs.getString("title"),
                    rs.getString("slug"),
                    rs.getString("author_name"),
                    rs.getString("language"),
                    rs.getString("cover_image_url"),
                    rs.getString("reading_status"),
                    "published".equals(rs.getString("publish_status")),
                    rs.getString("shelf"),
                    ts == null ? Instant.now() : ts.toInstant()
                );
            }
        );
        return ApiResponse.of(items, pagination);
    }

    @Transactional(readOnly = true)
    public boolean isBookmarked(UUID userId, UUID bookId) {
        Integer found = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM bookmarks WHERE user_id = :userId AND book_id = :bookId",
            new MapSqlParameterSource().addValue("userId", userId).addValue("bookId", bookId),
            Integer.class
        );
        return found != null && found > 0;
    }

    public record BookmarkAddResult(boolean created, BookmarkItemDto item) {
    }

    /**
     * BR-04: Idempotent bookmark creation (201 Created if newly inserted, 200 OK if already saved).
     * Only allows newly bookmarking PUBLISHED books (404 otherwise).
     */
    @Transactional
    public BookmarkAddResult addBookmark(UUID userId, UUID bookId) {
        Book book = bookRepository.findById(bookId)
            .filter(b -> b.getPublishStatus() == PublishStatus.PUBLISHED)
            .orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND,
                "BOOK_NOT_FOUND",
                "Không tìm thấy sách hoặc sách không còn công khai."
            ));

        MapSqlParameterSource params = new MapSqlParameterSource()
            .addValue("userId", userId)
            .addValue("bookId", bookId);

        int inserted = jdbcTemplate.update(
            """
            INSERT INTO bookmarks (user_id, book_id, created_at)
            VALUES (:userId, :bookId, NOW())
            ON CONFLICT (user_id, book_id) DO NOTHING
            """,
            params
        );

        BookmarkItemDto dto = jdbcTemplate.queryForObject(
            "SELECT shelf, created_at FROM bookmarks WHERE user_id = :userId AND book_id = :bookId",
            params,
            (rs, row) -> new BookmarkItemDto(
                book.getId(), book.getTitle(), book.getSlug(), book.getAuthorName(), book.getLanguage().getDbValue(),
                book.getCoverImageUrl(), book.getReadingStatus().getDbValue(), true, rs.getString("shelf"),
                rs.getTimestamp("created_at").toInstant()
            )
        );
        return new BookmarkAddResult(inserted > 0, dto);
    }

    @Transactional
    public void updateBookmarkShelf(UUID userId, UUID bookId, String shelf) {
        validateShelf(shelf);
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId)
            .addValue("bookId", bookId).addValue("shelf", shelf);
        int changed = jdbcTemplate.update("""
            UPDATE bookmarks SET shelf = :shelf WHERE user_id = :userId AND book_id = :bookId
            """, params);
        if (changed == 0) throw new ApiException(HttpStatus.NOT_FOUND, "BOOKMARK_NOT_FOUND", "Sách chưa có trong tủ.");
        if (shelf.equals("completed")) {
            params.addValue("year", LocalDate.now(READER_ZONE).getYear());
            jdbcTemplate.update("""
                INSERT INTO reader_completed_books (user_id, goal_year, book_id)
                VALUES (:userId, :year, :bookId) ON CONFLICT DO NOTHING
                """, params);
        }
    }

    private static void validateShelf(String shelf) {
        if (shelf == null || !SHELVES.contains(shelf)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_SHELF", "Kệ sách không hợp lệ.");
        }
    }

    @Transactional
    public void removeBookmark(UUID userId, UUID bookId) {
        jdbcTemplate.update(
            "DELETE FROM bookmarks WHERE user_id = :userId AND book_id = :bookId",
            new MapSqlParameterSource().addValue("userId", userId).addValue("bookId", bookId)
        );
    }

    @Transactional(readOnly = true)
    public ApiResponse<List<HistoryItemDto>> listHistory(UUID userId, int page, int pageSize) {
        validatePagination(page, pageSize);
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId);
        Long totalBoxed = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM reading_histories WHERE user_id = :userId",
            params,
            Long.class
        );
        long total = totalBoxed == null ? 0L : totalBoxed;
        ApiResponse.PaginationMeta pagination = ApiResponse.PaginationMeta.from(page, pageSize, total);
        long offset = (long) (page - 1) * (long) pageSize;
        if (total == 0 || offset >= total) {
            return ApiResponse.of(List.of(), pagination);
        }

        params.addValue("limit", pageSize);
        params.addValue("offset", offset);
        List<HistoryItemDto> items = jdbcTemplate.query(
            """
            SELECT b.id AS book_id, b.title AS book_title, b.slug AS book_slug,
                   b.author_name, b.language, b.cover_image_url, b.publish_status AS book_status,
                   rh.last_chapter_id, c.chapter_number, c.chapter_slug, c.title AS chapter_title,
                   c.publish_status AS chapter_status, rh.last_read_at
            FROM reading_histories rh
            JOIN books b ON b.id = rh.book_id
            LEFT JOIN chapters c ON c.id = rh.last_chapter_id AND c.book_id = rh.book_id
            WHERE rh.user_id = :userId
            ORDER BY rh.last_read_at DESC, rh.book_id ASC
            LIMIT :limit OFFSET :offset
            """,
            params,
            (rs, rowNum) -> {
                boolean bookAvailable = "published".equals(rs.getString("book_status"));
                UUID chapterId = rs.getObject("last_chapter_id", UUID.class);
                int chNumVal = rs.getInt("chapter_number");
                Integer chapterNumber = rs.wasNull() ? null : chNumVal;
                boolean chapterAvailable = bookAvailable
                    && chapterId != null
                    && "published".equals(rs.getString("chapter_status"));
                Timestamp ts = rs.getTimestamp("last_read_at");
                return new HistoryItemDto(
                    rs.getObject("book_id", UUID.class),
                    rs.getString("book_title"),
                    rs.getString("book_slug"),
                    rs.getString("author_name"),
                    rs.getString("language"),
                    rs.getString("cover_image_url"),
                    bookAvailable,
                    chapterId,
                    chapterNumber,
                    rs.getString("chapter_slug"),
                    rs.getString("chapter_title"),
                    chapterAvailable,
                    ts == null ? Instant.now() : ts.toInstant()
                );
            }
        );
        return ApiResponse.of(items, pagination);
    }

    /**
     * BR-12: Always updates (userId, bookId) to the most recently accessed published chapter,
     * regardless of whether chapterNumber is higher or lower than previously saved.
     */
    public HistoryItemDto upsertHistory(UUID userId, UUID bookId, UUID chapterId, String clientIp) {
        rateLimiter.consumeOrThrow(
            "history_upsert",
            userId + ":" + clientIp,
            HISTORY_UPSERT_LIMIT,
            HISTORY_UPSERT_WINDOW
        );

        HistoryItemDto result = requiresNewTx.execute(status -> {
            Book book = bookRepository.findById(bookId)
                .filter(b -> b.getPublishStatus() == PublishStatus.PUBLISHED)
                .orElseThrow(() -> new ApiException(
                    HttpStatus.NOT_FOUND,
                    "BOOK_NOT_FOUND",
                    "Không tìm thấy sách hoặc sách không còn công khai."
                ));

            Chapter chapter = chapterRepository.findByIdAndBookId(chapterId, bookId)
                .filter(c -> c.getPublishStatus() == PublishStatus.PUBLISHED)
                .orElseThrow(() -> new ApiException(
                    HttpStatus.NOT_FOUND,
                    "CHAPTER_NOT_FOUND",
                    "Không tìm thấy chương hoặc chương không còn công khai."
                ));

            MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("bookId", bookId)
                .addValue("chapterId", chapterId);

            jdbcTemplate.update(
                """
                INSERT INTO reading_histories (user_id, book_id, last_chapter_id, last_read_at)
                VALUES (:userId, :bookId, :chapterId, NOW())
                ON CONFLICT (user_id, book_id) DO UPDATE SET
                    last_chapter_id = EXCLUDED.last_chapter_id,
                    last_read_at = EXCLUDED.last_read_at
                """,
                params
            );
            jdbcTemplate.update("""
                INSERT INTO reader_chapter_days (user_id, read_date, chapter_id)
                VALUES (:userId, :today, :chapterId) ON CONFLICT DO NOTHING
                """, params.addValue("today", LocalDate.now(READER_ZONE)));

            Timestamp ts = jdbcTemplate.queryForObject(
                "SELECT last_read_at FROM reading_histories WHERE user_id = :userId AND book_id = :bookId",
                params,
                Timestamp.class
            );
            return new HistoryItemDto(
                book.getId(),
                book.getTitle(),
                book.getSlug(),
                book.getAuthorName(),
                book.getLanguage().getDbValue(),
                book.getCoverImageUrl(),
                true,
                chapter.getId(),
                chapter.getChapterNumber(),
                chapter.getChapterSlug(),
                chapter.getTitle(),
                true,
                ts == null ? Instant.now() : ts.toInstant()
            );
        });
        if (result == null) {
            throw new IllegalStateException("History upsert returned null");
        }
        return result;
    }

    @Transactional
    public void deleteHistory(UUID userId, UUID bookId) {
        jdbcTemplate.update(
            "DELETE FROM reading_histories WHERE user_id = :userId AND book_id = :bookId",
            new MapSqlParameterSource().addValue("userId", userId).addValue("bookId", bookId)
        );
    }

    /**
     * BR-22: Safe Resume Reading resolution:
     * - READY -> /books/{bookSlug}/chapters/{chapterSlug}
     * - CHAPTER_UNAVAILABLE -> /books/{bookSlug} + EX-12 message
     * - BOOK_UNAVAILABLE -> /books + EX-11 message
     * - NOT_STARTED -> /books/{bookSlug}
     */
    @Transactional(readOnly = true)
    public ResumeReadingDto resolveResume(UUID userId, UUID bookId) {
        Optional<Book> bookOpt = bookRepository.findById(bookId);
        if (bookOpt.isEmpty() || bookOpt.get().getPublishStatus() != PublishStatus.PUBLISHED) {
            return new ResumeReadingDto(
                "BOOK_UNAVAILABLE",
                "/books",
                "Cuốn sách này hiện không còn công khai.",
                null,
                null
            );
        }

        Book book = bookOpt.get();
        Optional<ReadingHistory> historyOpt = readingHistoryRepository.findById(new ReadingHistoryId(userId, bookId));
        if (historyOpt.isEmpty()) {
            return new ResumeReadingDto(
                "NOT_STARTED",
                "/books/" + book.getSlug(),
                null,
                book.getSlug(),
                null
            );
        }

        UUID lastChapterId = historyOpt.get().getLastChapterId();
        if (lastChapterId == null) {
            return new ResumeReadingDto(
                "CHAPTER_UNAVAILABLE",
                "/books/" + book.getSlug(),
                "Chương bạn đọc gần nhất không còn khả dụng. Vui lòng chọn chương khác.",
                book.getSlug(),
                null
            );
        }

        Optional<Chapter> chapterOpt = chapterRepository.findByIdAndBookId(lastChapterId, bookId)
            .filter(c -> c.getPublishStatus() == PublishStatus.PUBLISHED);
        if (chapterOpt.isEmpty()) {
            return new ResumeReadingDto(
                "CHAPTER_UNAVAILABLE",
                "/books/" + book.getSlug(),
                "Chương bạn đọc gần nhất không còn khả dụng. Vui lòng chọn chương khác.",
                book.getSlug(),
                null
            );
        }

        Chapter chapter = chapterOpt.get();
        return new ResumeReadingDto(
            "READY",
            "/books/" + book.getSlug() + "/chapters/" + chapter.getChapterSlug(),
            null,
            book.getSlug(),
            chapter.getChapterSlug()
        );
    }

    private void validatePagination(int page, int pageSize) {
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (page < 1 || page > MAX_PAGE) {
            errors.put("page", List.of("Số trang phải nằm trong khoảng 1 đến " + MAX_PAGE + "."));
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            errors.put("pageSize", List.of("Kích thước trang phải nằm trong khoảng 1 đến " + MAX_PAGE_SIZE + "."));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Tham số phân trang không hợp lệ.", errors);
        }
    }
}
