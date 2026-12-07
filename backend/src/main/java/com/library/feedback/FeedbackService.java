package com.library.feedback;

import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import com.library.common.api.ApiResponse.PaginationMeta;
import com.library.feedback.FeedbackDtos.Comment;
import com.library.feedback.FeedbackDtos.RatingSummary;
import com.library.feedback.FeedbackDtos.ReaderRating;
import com.library.feedback.FeedbackDtos.ThreadPage;
import com.library.security.DatabaseRateLimiter;
import java.sql.Types;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedbackService {

    private static final RowMapper<Comment> COMMENT_MAPPER = (rs, row) -> new Comment(
        rs.getObject("id", UUID.class), rs.getString("display_name"), rs.getString("body"),
        rs.getTimestamp("created_at").toInstant(), rs.getLong("reply_count")
    );

    private final NamedParameterJdbcTemplate jdbc;
    private final DatabaseRateLimiter rateLimiter;

    public FeedbackService(NamedParameterJdbcTemplate jdbc, DatabaseRateLimiter rateLimiter) {
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResponse<ThreadPage> list(UUID bookId, UUID chapterId, int page) {
        MapSqlParameterSource params = target(bookId, chapterId);
        requirePublished(params, chapterId, false);
        String filter = targetFilter("c", chapterId);
        RatingSummary rating = jdbc.queryForObject("""
            SELECT COALESCE(ROUND(AVG(c.score), 2), 0) AS average, COUNT(*) AS total
            FROM feedback_ratings c WHERE
            """ + filter, params, (rs, row) -> new RatingSummary(rs.getDouble("average"), rs.getLong("total")));
        String where = filter + " AND c.parent_id IS NULL AND NOT c.hidden";
        Page request = new Page(page, 10);
        long total = countComments(where, params);
        List<Comment> comments = jdbc.query("""
            SELECT c.id, u.display_name, c.body, c.created_at,
                (SELECT COUNT(*) FROM feedback_comments child WHERE child.parent_id = c.id AND NOT child.hidden) AS reply_count
            FROM feedback_comments c JOIN users u ON u.id = c.user_id
            WHERE %s
            ORDER BY c.created_at DESC, c.id DESC
            LIMIT :limit OFFSET :offset
            """.formatted(where), request.bind(params), COMMENT_MAPPER);
        return ApiResponse.of(new ThreadPage(rating, comments), request.metadata(total));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiResponse<List<Comment>> replies(UUID bookId, UUID chapterId, UUID commentId, int page) {
        MapSqlParameterSource params = target(bookId, chapterId).addValue("parentId", commentId);
        requirePublished(params, chapterId, false);
        requireVisibleRoot(params, chapterId, false);
        String where = targetFilter("c", chapterId) + " AND c.parent_id = :parentId AND NOT c.hidden";
        Page request = new Page(page, 10);
        long total = countComments(where, params);
        List<Comment> replies = jdbc.query("""
            SELECT c.id, u.display_name, c.body, c.created_at, 0 AS reply_count
            FROM feedback_comments c JOIN users u ON u.id = c.user_id
            WHERE %s
            ORDER BY c.created_at, c.id
            LIMIT :limit OFFSET :offset
            """.formatted(where), request.bind(params), COMMENT_MAPPER);
        return ApiResponse.of(replies, request.metadata(total));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReaderRating getRating(UUID reader, UUID bookId, UUID chapterId) {
        MapSqlParameterSource params = target(bookId, chapterId).addValue("reader", reader);
        requirePublished(params, chapterId, false);
        List<Integer> rows = jdbc.query("SELECT c.score FROM feedback_ratings c WHERE c.user_id = :reader AND "
            + targetFilter("c", chapterId), params, (rs, row) -> rs.getInt("score"));
        return new ReaderRating(rows.isEmpty() ? null : rows.getFirst());
    }

    @Transactional
    public ReaderRating rate(UUID reader, UUID bookId, UUID chapterId, int score) {
        consume("feedback-rating", reader, 30);
        MapSqlParameterSource params = target(bookId, chapterId).addValue("reader", reader).addValue("score", score);
        requirePublished(params, chapterId, true);
        jdbc.update("""
            INSERT INTO feedback_ratings (user_id, book_id, chapter_id, score)
            VALUES (:reader, :bookId, :chapterId, :score)
            ON CONFLICT ON CONSTRAINT uq_feedback_rating_target DO UPDATE
            SET score = EXCLUDED.score, updated_at = NOW()
            """, params);
        return new ReaderRating(score);
    }

    @Transactional
    public Comment comment(UUID reader, UUID bookId, UUID chapterId, UUID parentId, String body) {
        consume("feedback-comment", reader, 10);
        MapSqlParameterSource params = target(bookId, chapterId)
            .addValue("id", UUID.randomUUID()).addValue("reader", reader)
            .addValue("parentId", parentId, Types.OTHER).addValue("body", body.strip());
        requirePublished(params, chapterId, true);
        if (parentId != null) {
            requireVisibleRoot(params, chapterId, true);
        }
        return jdbc.queryForObject("""
            WITH inserted AS (
                INSERT INTO feedback_comments (id, user_id, book_id, chapter_id, parent_id, body)
                VALUES (:id, :reader, :bookId, :chapterId, :parentId, :body)
                RETURNING id, user_id, body, created_at
            )
            SELECT i.id, u.display_name, i.body, i.created_at, 0 AS reply_count
            FROM inserted i JOIN users u ON u.id = i.user_id
            """, params, COMMENT_MAPPER);
    }

    @Transactional
    public void report(UUID reader, UUID bookId, UUID chapterId, UUID commentId, String reason) {
        consume("feedback-report", reader, 10);
        MapSqlParameterSource params = target(bookId, chapterId)
            .addValue("id", commentId).addValue("reader", reader).addValue("reason", reason.strip());
        requirePublished(params, chapterId, true);
        requireRow("""
            SELECT root.id FROM feedback_comments c
            JOIN feedback_comments root ON root.id = COALESCE(c.parent_id, c.id)
            WHERE c.id = :id AND NOT c.hidden AND NOT root.hidden AND %s
            FOR SHARE OF c, root
            """.formatted(targetFilter("c", chapterId)), params, "Không tìm thấy bình luận.");
        jdbc.update("""
            INSERT INTO feedback_reports (comment_id, user_id, reason) VALUES (:id, :reader, :reason)
            ON CONFLICT (comment_id, user_id) DO NOTHING
            """, params);
    }

    private void requirePublished(MapSqlParameterSource params, UUID chapterId, boolean lock) {
        String forShare = lock ? " FOR SHARE" : "";
        requireRow("SELECT id FROM books WHERE id = :bookId AND publish_status = 'published'" + forShare,
            params, "Không tìm thấy sách.");
        if (chapterId != null) {
            requireRow("""
                SELECT id FROM chapters WHERE id = :chapterId AND book_id = :bookId AND publish_status = 'published'
                """ + forShare, params, "Không tìm thấy chương.");
        }
    }

    private void requireVisibleRoot(MapSqlParameterSource params, UUID chapterId, boolean lock) {
        requireRow("SELECT c.id FROM feedback_comments c WHERE c.id = :parentId AND c.parent_id IS NULL AND NOT c.hidden AND "
            + targetFilter("c", chapterId) + (lock ? " FOR SHARE" : ""), params, "Không tìm thấy bình luận gốc.");
    }

    private void requireRow(String sql, MapSqlParameterSource params, String message) {
        if (jdbc.queryForList(sql, params, UUID.class).isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FEEDBACK_NOT_FOUND", message);
        }
    }

    private long countComments(String filter, MapSqlParameterSource params) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM feedback_comments c WHERE " + filter, params, Long.class);
    }

    private static MapSqlParameterSource target(UUID bookId, UUID chapterId) {
        return new MapSqlParameterSource().addValue("bookId", bookId).addValue("chapterId", chapterId, Types.OTHER);
    }

    private static String targetFilter(String alias, UUID chapterId) {
        return alias + ".book_id = :bookId AND " + alias + ".chapter_id " + (chapterId == null ? "IS NULL" : "= :chapterId");
    }

    private void consume(String scope, UUID reader, int limit) {
        rateLimiter.consumeOrThrow(scope, reader.toString(), limit, Duration.ofMinutes(5));
    }

    record Page(int number, int size) {
        Page {
            if (number < 1 || number > 10_000) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PAGE", "Số trang không hợp lệ.");
            }
        }

        MapSqlParameterSource bind(MapSqlParameterSource params) {
            return params.addValue("limit", size).addValue("offset", (number - 1) * size);
        }

        PaginationMeta metadata(long total) {
            return PaginationMeta.from(number, size, total);
        }
    }
}
