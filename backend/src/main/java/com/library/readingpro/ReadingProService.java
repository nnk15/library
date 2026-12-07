package com.library.readingpro;

import com.library.common.api.ApiException;
import com.library.common.api.ApiResponse;
import com.library.readingpro.ReadingProDtos.CreateNoteRequest;
import com.library.readingpro.ReadingProDtos.Note;
import com.library.readingpro.ReadingProDtos.Position;
import com.library.readingpro.ReadingProDtos.UpdateNoteRequest;
import com.library.readingpro.ReadingProDtos.UpdatePositionRequest;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReadingProService {

    private static final String PUBLISHED_CHAPTER = """
        FROM chapters c JOIN books b ON b.id = c.book_id
        WHERE c.id = :chapterId AND c.publish_status = 'published' AND b.publish_status = 'published'
        """;

    private static final String NOTE_DATA = """
        SELECT n.id, n.chapter_id, n.start_offset, n.end_offset, n.quote, n.note, n.color, n.created_at,
               c.chapter_number, c.title AS chapter_title, c.chapter_slug, b.title AS book_title, b.slug AS book_slug,
               (c.publish_status = 'published' AND b.publish_status = 'published') AS chapter_available
        FROM reading_notes n JOIN chapters c ON c.id = n.chapter_id JOIN books b ON b.id = c.book_id
        """;

    private static final RowMapper<Note> NOTE_ROW = (rs, row) -> new Note(
        rs.getObject("id", UUID.class), rs.getObject("chapter_id", UUID.class), rs.getInt("chapter_number"),
        rs.getString("chapter_title"), rs.getString("chapter_slug"), rs.getString("book_title"),
        rs.getString("book_slug"), rs.getBoolean("chapter_available"), rs.getInt("start_offset"),
        rs.getInt("end_offset"), rs.getString("quote"), rs.getString("note"), rs.getString("color"),
        rs.getObject("created_at", OffsetDateTime.class).toInstant()
    );

    private final JdbcClient database;

    public ReadingProService(JdbcClient database) {
        this.database = database;
    }

    @Transactional(readOnly = true)
    public Position getPosition(UUID userId, UUID chapterId) {
        BigDecimal percentage = database.sql("SELECT c.id " + PUBLISHED_CHAPTER)
            .param("chapterId", chapterId).query(UUID.class).optional()
            .map(id -> database.sql("""
                SELECT percentage FROM chapter_reading_positions WHERE user_id = :userId AND chapter_id = :chapterId
                """).param("userId", userId).param("chapterId", id).query(BigDecimal.class).optional()
                .orElse(BigDecimal.ZERO))
            .orElseThrow(ReadingProService::chapterMissing);
        return new Position(percentage);
    }

    @Transactional
    public Position savePosition(UUID userId, UUID chapterId, UpdatePositionRequest request) {
        database.sql("SELECT c.id " + PUBLISHED_CHAPTER + " FOR SHARE OF b, c")
            .param("chapterId", chapterId).query(UUID.class).optional().orElseThrow(ReadingProService::chapterMissing);
        database.sql("""
            INSERT INTO chapter_reading_positions (user_id, chapter_id, percentage)
            VALUES (:userId, :chapterId, :percentage)
            ON CONFLICT (user_id, chapter_id) DO UPDATE SET percentage = EXCLUDED.percentage
            """).param("userId", userId).param("chapterId", chapterId).param("percentage", request.percentage()).update();
        return new Position(request.percentage());
    }

    @Transactional(readOnly = true)
    public ApiResponse<List<Note>> listNotes(UUID userId, UUID chapterId, int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGINATION", "Thông số phân trang không hợp lệ.");
        }
        String filter = " WHERE n.user_id = :userId" + (chapterId == null ? "" : " AND n.chapter_id = :chapterId");
        JdbcClient.StatementSpec count = database.sql("SELECT count(*) FROM reading_notes n" + filter).param("userId", userId);
        JdbcClient.StatementSpec select = database.sql(NOTE_DATA + filter + """
             ORDER BY n.created_at DESC, n.id DESC LIMIT :limit OFFSET :offset
            """).param("userId", userId).param("limit", pageSize).param("offset", (long) (page - 1) * pageSize);
        if (chapterId != null) {
            count.param("chapterId", chapterId);
            select.param("chapterId", chapterId);
        }
        return ApiResponse.of(select.query(NOTE_ROW).list(), ApiResponse.PaginationMeta.from(page, pageSize, count.query(Long.class).single()));
    }

    @Transactional
    public Note addNote(UUID userId, CreateNoteRequest request) {
        String content = database.sql("SELECT c.content " + PUBLISHED_CHAPTER + " FOR SHARE OF b, c")
            .param("chapterId", request.chapterId()).query(String.class).optional().orElseThrow(ReadingProService::chapterMissing);
        int start = request.startOffset();
        int end = request.endOffset();
        // Browser text selections and Java Strings both use UTF-16 offsets.
        if (start >= end || end > content.length() || end - start != request.quote().length()
            || Character.isLowSurrogate(content.charAt(start)) || Character.isHighSurrogate(content.charAt(end - 1))
            || !content.regionMatches(start, request.quote(), 0, end - start)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_QUOTE", "Trích dẫn không khớp với nội dung chương.");
        }
        UUID id = UUID.randomUUID();
        database.sql("""
            INSERT INTO reading_notes (id, user_id, chapter_id, start_offset, end_offset, quote, note, color)
            VALUES (:id, :userId, :chapterId, :start, :end, :quote, :note, :color)
            """).param("id", id).param("userId", userId).param("chapterId", request.chapterId())
            .param("start", start).param("end", end).param("quote", request.quote())
            .param("note", request.note().strip()).param("color", request.color()).update();
        return findNote(userId, id);
    }

    @Transactional
    public Note updateNote(UUID userId, UUID noteId, UpdateNoteRequest request) {
        int updated = database.sql("""
            UPDATE reading_notes SET note = :note, color = :color WHERE user_id = :userId AND id = :id
            """).param("note", request.note().strip()).param("color", request.color())
            .param("userId", userId).param("id", noteId).update();
        if (updated == 0) throw noteMissing();
        return findNote(userId, noteId);
    }

    public void deleteNote(UUID userId, UUID noteId) {
        int deleted = database.sql("DELETE FROM reading_notes WHERE user_id = :userId AND id = :id")
            .param("userId", userId).param("id", noteId).update();
        if (deleted == 0) throw noteMissing();
    }

    private Note findNote(UUID userId, UUID noteId) {
        return database.sql(NOTE_DATA + " WHERE n.user_id = :userId AND n.id = :id")
            .param("userId", userId).param("id", noteId).query(NOTE_ROW).optional().orElseThrow(ReadingProService::noteMissing);
    }

    private static ApiException chapterMissing() {
        return new ApiException(HttpStatus.NOT_FOUND, "CHAPTER_NOT_FOUND", "Không tìm thấy chương đã xuất bản.");
    }

    private static ApiException noteMissing() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOTE_NOT_FOUND", "Không tìm thấy ghi chú.");
    }
}
