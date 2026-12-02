package com.library.admin;

import com.library.admin.AdminDtos.AdminDashboardDto;
import com.library.admin.AdminDtos.AdminReaderDto;
import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import com.library.security.SessionRevocationService;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import com.library.user.UserStatus;
import java.sql.Timestamp;
import java.time.Instant;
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
 * Admin Dashboard & Reader Account Governance Service (Slice 09 — FR-09, FR-12, BR-14, UF-19).
 */
@Service
public class AdminService {

    private static final int MAX_PAGE = 10_000;
    private static final int MAX_PAGE_SIZE = 50;

    private final UserRepository userRepository;
    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final SessionRevocationService sessionRevocationService;

    public AdminService(
        UserRepository userRepository,
        NamedParameterJdbcTemplate jdbcTemplate,
        SessionRevocationService sessionRevocationService
    ) {
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.sessionRevocationService = sessionRevocationService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardDto getDashboardStats() {
        return jdbcTemplate.queryForObject(
            """
            SELECT
                (SELECT COUNT(*) FROM books) AS total_books,
                (SELECT COUNT(*) FROM books WHERE publish_status = 'published') AS published_books,
                (SELECT COUNT(*) FROM books WHERE publish_status = 'draft') AS draft_books,
                (SELECT COUNT(*) FROM books WHERE publish_status = 'hidden') AS hidden_books,
                (SELECT COUNT(*) FROM categories) AS total_categories,
                (SELECT COUNT(*) FROM chapters) AS total_chapters,
                (SELECT COUNT(*) FROM chapters WHERE publish_status = 'published') AS published_chapters,
                (SELECT COUNT(*) FROM users WHERE role = 'reader') AS total_readers,
                (SELECT COUNT(*) FROM users WHERE role = 'reader' AND status = 'active') AS active_readers,
                (SELECT COUNT(*) FROM users WHERE role = 'reader' AND status = 'locked') AS locked_readers
            """,
            new MapSqlParameterSource(),
            (rs, rowNum) -> new AdminDashboardDto(
                rs.getLong("total_books"),
                rs.getLong("published_books"),
                rs.getLong("draft_books"),
                rs.getLong("hidden_books"),
                rs.getLong("total_categories"),
                rs.getLong("total_chapters"),
                rs.getLong("published_chapters"),
                rs.getLong("total_readers"),
                rs.getLong("active_readers"),
                rs.getLong("locked_readers")
            )
        );
    }

    @Transactional(readOnly = true)
    public ApiResponse<List<AdminReaderDto>> listReaders(
        String q,
        String statusRaw,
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
        UserStatus statusFilter = null;
        if (statusRaw != null && !statusRaw.isBlank()) {
            try {
                statusFilter = UserStatus.fromDbValue(statusRaw.trim().toLowerCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                errors.put("status", List.of("Trạng thái không hợp lệ (active hoặc locked)."));
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR", "Tham số lọc độc giả không hợp lệ.", errors);
        }

        StringBuilder where = new StringBuilder(" WHERE role = 'reader'");
        MapSqlParameterSource params = new MapSqlParameterSource();

        if (q != null && !q.isBlank()) {
            where.append(" AND (LOWER(email) LIKE :qPattern ESCAPE '\\' OR LOWER(display_name) LIKE :qPattern ESCAPE '\\')");
            params.addValue("qPattern", "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%");
        }
        if (statusFilter != null) {
            where.append(" AND status = :status");
            params.addValue("status", statusFilter.getDbValue());
        }

        Long totalBoxed = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users" + where, params, Long.class);
        long total = totalBoxed == null ? 0L : totalBoxed;
        ApiResponse.PaginationMeta pagination = ApiResponse.PaginationMeta.from(page, pageSize, total);
        long offset = (long) (page - 1) * (long) pageSize;
        if (total == 0 || offset >= total) {
            return ApiResponse.of(List.of(), pagination);
        }

        params.addValue("limit", pageSize);
        params.addValue("offset", offset);
        List<AdminReaderDto> items = jdbcTemplate.query(
            """
            SELECT id, email, display_name, status, created_at, updated_at
            FROM users
            """ + where + " ORDER BY created_at DESC, id ASC LIMIT :limit OFFSET :offset",
            params,
            (rs, rowNum) -> {
                Timestamp createdTs = rs.getTimestamp("created_at");
                Timestamp updatedTs = rs.getTimestamp("updated_at");
                return new AdminReaderDto(
                    rs.getObject("id", UUID.class),
                    rs.getString("email"),
                    rs.getString("display_name"),
                    rs.getString("status"),
                    createdTs == null ? Instant.now() : createdTs.toInstant(),
                    updatedTs == null ? Instant.now() : updatedTs.toInstant()
                );
            }
        );
        return ApiResponse.of(items, pagination);
    }

    /**
     * BR-14 & UF-19:
     * - Blocks modifying self or non-Reader accounts.
     * - Locking increments auth_revision and revokes all active Spring Sessions immediately.
     * - Unlocking restores status to ACTIVE (previous sessions remain permanently invalid).
     */
    @Transactional
    public AdminReaderDto updateReaderStatus(UUID adminId, UUID targetUserId, String statusRaw) {
        if (adminId.equals(targetUserId)) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "CANNOT_MODIFY_SELF",
                "Không thể tự khóa hoặc thay đổi trạng thái chính tài khoản quản trị của bạn."
            );
        }
        UserStatus targetStatus;
        try {
            targetStatus = UserStatus.fromDbValue(statusRaw == null ? "" : statusRaw.trim().toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "VALIDATION_ERROR",
                "Trạng thái tài khoản không hợp lệ.",
                Map.of("status", List.of("Trạng thái chỉ nhận 'active' hoặc 'locked'."))
            );
        }

        User user = userRepository.findByIdForUpdate(targetUserId)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản độc giả."));

        if (user.getRole() != UserRole.READER) {
            throw new ApiException(
                HttpStatus.FORBIDDEN,
                "FORBIDDEN",
                "Chỉ được phép khóa hoặc mở khóa tài khoản có vai trò Độc giả."
            );
        }

        user.setStatus(targetStatus);
        if (targetStatus == UserStatus.LOCKED) {
            user.incrementAuthRevision();
            sessionRevocationService.scheduleSessionCleanup(targetUserId);
        }

        User saved = userRepository.saveAndFlush(user);
        return AdminReaderDto.from(saved);
    }

    private String escapeLike(String value) {
        return value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
    }
}
