package com.library.account;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReadingInsightsService {
    private final NamedParameterJdbcTemplate jdbc;

    public ReadingInsightsService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Insights get(UUID userId) {
        return read(userId, LocalDate.now(AccountService.READER_ZONE));
    }

    @Transactional
    public Insights setGoal(UUID userId, int target) {
        LocalDate today = LocalDate.now(AccountService.READER_ZONE);
        jdbc.update("""
            INSERT INTO reader_goals (user_id, goal_year, target) VALUES (:user, :year, :target)
            ON CONFLICT (user_id, goal_year) DO UPDATE SET target = EXCLUDED.target
            """, new MapSqlParameterSource("user", userId).addValue("year", today.getYear()).addValue("target", target));
        return read(userId, today);
    }

    private Insights read(UUID userId, LocalDate today) {
        MapSqlParameterSource values = new MapSqlParameterSource("user", userId)
            .addValue("today", today)
            .addValue("week", today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
            .addValue("month", today.withDayOfMonth(1))
            .addValue("year", today.getYear());
        List<LocalDate> days = jdbc.query("""
            SELECT DISTINCT read_date FROM reader_chapter_days
            WHERE user_id = :user AND read_date <= :today ORDER BY read_date DESC
            """, values, (row, idx) -> row.getObject(1, LocalDate.class));
        return jdbc.queryForObject("""
            SELECT (
                SELECT COUNT(*) FROM reader_chapter_days WHERE user_id = :user AND read_date BETWEEN :week AND :today
              ) AS week_count, (
                SELECT COUNT(*) FROM reader_chapter_days WHERE user_id = :user AND read_date BETWEEN :month AND :today
              ) AS month_count, (
                SELECT COUNT(*) FROM reader_completed_books WHERE user_id = :user AND goal_year = :year
              ) AS completed, (
                SELECT target FROM reader_goals WHERE user_id = :user AND goal_year = :year
              ) AS target
            """, values, (row, idx) -> new Insights(
            streak(days, today), row.getLong("week_count"), row.getLong("month_count"), today.getYear(),
            row.getInt("completed"), row.getObject("target", Integer.class)
        ));
    }

    static int streak(List<LocalDate> days, LocalDate today) {
        LocalDate expected = !days.isEmpty() && days.getFirst().equals(today) ? today : today.minusDays(1);
        int count = 0;
        for (LocalDate day : days) {
            if (!day.equals(expected)) break;
            count++;
            expected = expected.minusDays(1);
        }
        return count;
    }

    public record Insights(int streak, long chaptersThisWeek, long chaptersThisMonth, int year, int completedBooks, Integer target) {}
}
