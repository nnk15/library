package com.library.admin;

import com.library.common.api.ApiException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAnalyticsService {

    private static final ZoneId LIBRARY_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final NamedParameterJdbcTemplate jdbc;

    public AdminAnalyticsService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Analytics analytics(String period) {
        LocalDate today = LocalDate.now(LIBRARY_ZONE);
        LocalDate firstDate = switch (period) {
            case "day" -> today.minusDays(29);
            case "week" -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(11);
            default -> throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_PERIOD", "Chỉ có thể xem theo ngày hoặc tuần.");
        };
        MapSqlParameterSource params = new MapSqlParameterSource()
            .addValue("period", period)
            .addValue("start", firstDate)
            .addValue("today", today)
            .addValue("startTime", Timestamp.from(firstDate.atStartOfDay(LIBRARY_ZONE).toInstant()))
            .addValue("endTime", Timestamp.from(today.plusDays(1).atStartOfDay(LIBRARY_ZONE).toInstant()));

        List<TrendPoint> series = jdbc.query("""
            WITH periods AS (
                SELECT CAST(bucket AS date) AS start_date
                FROM generate_series(CAST(:start AS timestamp), CAST(:today AS timestamp), CAST('1 ' || :period AS interval)) AS s(bucket)
            ), views AS (
                SELECT CAST(date_trunc(:period, CAST(view_date AS timestamp)) AS date) AS start_date, SUM(view_count) AS total
                FROM book_daily_views WHERE view_date BETWEEN :start AND :today GROUP BY 1
            ), readers AS (
                SELECT CAST(date_trunc(:period, timezone('Asia/Ho_Chi_Minh', created_at)) AS date) AS start_date, COUNT(*) AS total
                FROM users WHERE role = 'reader' AND created_at >= :startTime AND created_at < :endTime GROUP BY 1
            ), reports AS (
                SELECT CAST(date_trunc(:period, timezone('Asia/Ho_Chi_Minh', created_at)) AS date) AS start_date, COUNT(*) AS total
                FROM feedback_reports WHERE created_at >= :startTime AND created_at < :endTime GROUP BY 1
            )
            SELECT p.start_date, COALESCE(v.total, 0) AS views, COALESCE(u.total, 0) AS readers, COALESCE(r.total, 0) AS reports
            FROM periods p LEFT JOIN views v USING (start_date) LEFT JOIN readers u USING (start_date)
            LEFT JOIN reports r USING (start_date) ORDER BY p.start_date
            """, params, (rs, row) -> new TrendPoint(rs.getObject("start_date", LocalDate.class),
            rs.getLong("views"), rs.getLong("readers"), rs.getLong("reports")));
        List<BookRank> topBooks = jdbc.query("""
            SELECT b.id, b.title, b.author_name, SUM(v.view_count) AS views
            FROM book_daily_views v JOIN books b ON b.id = v.book_id
            WHERE v.view_date BETWEEN :start AND :today
            GROUP BY b.id, b.title, b.author_name
            ORDER BY views DESC, b.title, b.id LIMIT 10
            """, params, (rs, row) -> new BookRank(rs.getObject("id", UUID.class), rs.getString("title"),
            rs.getString("author_name"), rs.getLong("views")));
        List<AuthorRank> topAuthors = jdbc.query("""
            SELECT b.author_name, SUM(v.view_count) AS views
            FROM book_daily_views v JOIN books b ON b.id = v.book_id
            WHERE v.view_date BETWEEN :start AND :today
            GROUP BY b.author_name ORDER BY views DESC, b.author_name LIMIT 10
            """, params, (rs, row) -> new AuthorRank(rs.getString("author_name"), rs.getLong("views")));
        long openReports = jdbc.queryForObject("SELECT COUNT(*) FROM feedback_reports WHERE resolved_at IS NULL", params, Long.class);
        return new Analytics(firstDate, today, series, topBooks, topAuthors, openReports);
    }

    public record TrendPoint(LocalDate startDate, long views, long newReaders, long reports) {}

    public record BookRank(UUID id, String title, String author, long views) {}

    public record AuthorRank(String author, long views) {}

    public record Analytics(
        LocalDate startDate, LocalDate endDate, List<TrendPoint> series,
        List<BookRank> topBooks, List<AuthorRank> topAuthors, long openReports
    ) {}
}
