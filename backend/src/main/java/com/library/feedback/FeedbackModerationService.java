package com.library.feedback;

import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import com.library.feedback.FeedbackDtos.ModerationComment;
import com.library.feedback.FeedbackDtos.ModerationReport;
import com.library.feedback.FeedbackService.Page;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedbackModerationService {

    private final NamedParameterJdbcTemplate jdbc;

    public FeedbackModerationService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResponse<List<ModerationComment>> comments(String filter, int page) {
        String condition = switch (filter) {
            case "reported" -> """
                WHERE EXISTS (SELECT 1 FROM feedback_reports r WHERE r.comment_id = c.id AND r.resolved_at IS NULL)
                """;
            case "hidden" -> "WHERE c.hidden OR root.hidden";
            case "all" -> "";
            default -> throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_FILTER", "Bộ lọc bình luận không hợp lệ.");
        };
        String selection = "FROM feedback_comments c LEFT JOIN feedback_comments root ON root.id = c.parent_id " + condition;
        Page request = new Page(page, 15);
        MapSqlParameterSource params = request.bind(new MapSqlParameterSource());
        long total = jdbc.queryForObject("SELECT COUNT(*) " + selection, params, Long.class);
        List<ModerationComment> comments = jdbc.query("""
            WITH page AS (
                SELECT c.*, COALESCE(root.hidden, FALSE) AS thread_hidden
                %s
                ORDER BY c.created_at DESC, c.id DESC LIMIT :limit OFFSET :offset
            )
            SELECT p.id, p.parent_id, p.body, p.created_at, p.hidden, p.thread_hidden, u.display_name,
                b.title AS book_title, ch.title AS chapter_title, reports.total, reports.open
            FROM page p
            JOIN users u ON u.id = p.user_id
            JOIN books b ON b.id = p.book_id
            LEFT JOIN chapters ch ON ch.id = p.chapter_id
            CROSS JOIN LATERAL (
                SELECT COUNT(*) AS total, COUNT(*) FILTER (WHERE r.resolved_at IS NULL) AS open
                FROM feedback_reports r WHERE r.comment_id = p.id
            ) reports
            ORDER BY p.created_at DESC, p.id DESC
            """.formatted(selection), params, (rs, row) -> new ModerationComment(
                rs.getObject("id", UUID.class), rs.getObject("parent_id", UUID.class), rs.getString("display_name"),
                rs.getString("body"), rs.getTimestamp("created_at").toInstant(), rs.getString("book_title"),
                rs.getString("chapter_title"), rs.getBoolean("hidden"), rs.getBoolean("thread_hidden"),
                rs.getLong("total"), rs.getLong("open")
            ));
        return ApiResponse.of(comments, request.metadata(total));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResponse<List<ModerationReport>> reports(UUID id, int page) {
        Page request = new Page(page, 10);
        MapSqlParameterSource params = request.bind(new MapSqlParameterSource("id", id));
        requireComment(params, false);
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM feedback_reports WHERE comment_id = :id", params, Long.class);
        List<ModerationReport> reports = jdbc.query("""
            SELECT u.display_name, r.reason, r.created_at, r.resolved_at IS NOT NULL AS resolved
            FROM feedback_reports r JOIN users u ON u.id = r.user_id WHERE r.comment_id = :id
            ORDER BY r.resolved_at IS NOT NULL, r.created_at DESC, r.user_id
            LIMIT :limit OFFSET :offset
            """, params, (rs, row) -> new ModerationReport(
            rs.getString("display_name"), rs.getString("reason"), rs.getTimestamp("created_at").toInstant(), rs.getBoolean("resolved")
        ));
        return ApiResponse.of(reports, request.metadata(total));
    }

    @Transactional
    public void setHidden(UUID id, boolean hidden) {
        MapSqlParameterSource params = new MapSqlParameterSource("id", id).addValue("hidden", hidden);
        if (jdbc.update("UPDATE feedback_comments SET hidden = :hidden WHERE id = :id", params) == 0) {
            throw missingComment();
        }
    }

    @Transactional
    public void resolveReports(UUID id) {
        MapSqlParameterSource params = new MapSqlParameterSource("id", id);
        requireComment(params, true);
        jdbc.update("UPDATE feedback_reports SET resolved_at = NOW() WHERE comment_id = :id AND resolved_at IS NULL", params);
    }

    private void requireComment(MapSqlParameterSource params, boolean lock) {
        if (jdbc.queryForList("SELECT id FROM feedback_comments WHERE id = :id" + (lock ? " FOR UPDATE" : ""), params, UUID.class).isEmpty()) {
            throw missingComment();
        }
    }

    private ApiException missingComment() {
        return new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND", "Không tìm thấy bình luận.");
    }
}
