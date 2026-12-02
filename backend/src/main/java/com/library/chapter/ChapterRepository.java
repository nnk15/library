package com.library.chapter;

import com.library.common.enums.PublishStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChapterRepository extends JpaRepository<Chapter, UUID> {

    List<Chapter> findByBookIdOrderByChapterNumberAsc(UUID bookId);

    List<Chapter> findByBookIdAndPublishStatusOrderByChapterNumberAsc(UUID bookId, PublishStatus status);

    Optional<Chapter> findByIdAndBookId(UUID id, UUID bookId);

    Optional<Chapter> findByBookIdAndChapterSlug(UUID bookId, String chapterSlug);

    Optional<Chapter> findByBookIdAndChapterSlugAndPublishStatus(UUID bookId, String chapterSlug, PublishStatus status);

    boolean existsByBookIdAndChapterNumber(UUID bookId, int chapterNumber);

    boolean existsByBookIdAndChapterNumberAndIdNot(UUID bookId, int chapterNumber, UUID id);

    boolean existsByBookIdAndChapterSlug(UUID bookId, String chapterSlug);

    long countByBookId(UUID bookId);

    long countByBookIdAndPublishStatus(UUID bookId, PublishStatus status);

    @Query("select coalesce(max(c.chapterNumber), 0) from Chapter c where c.book.id = :bookId")
    int findMaxChapterNumber(@Param("bookId") UUID bookId);

    @Query("select max(c.firstPublishedAt) from Chapter c where c.book.id = :bookId and c.publishStatus = :status")
    Optional<Instant> findMaxFirstPublishedAt(@Param("bookId") UUID bookId, @Param("status") PublishStatus status);

    @Query(value = """
        SELECT c.book_id AS "bookId",
               COUNT(*) AS "totalCount",
               COUNT(*) FILTER (WHERE c.publish_status = 'published') AS "publishedCount"
        FROM chapters c
        WHERE c.book_id IN (:bookIds)
        GROUP BY c.book_id
        """, nativeQuery = true)
    List<BookChapterCountRow> findChapterCountsByBookIds(@Param("bookIds") Collection<UUID> bookIds);

    @Query(value = """
        SELECT c.id AS "id",
               c.book_id AS "bookId",
               c.chapter_number AS "chapterNumber",
               c.chapter_slug AS "chapterSlug",
               c.title AS "title",
               c.publish_status AS "publishStatus",
               c.first_published_at AS "firstPublishedAt",
               OCTET_LENGTH(c.content) AS "contentBytes",
               c.created_at AS "createdAt",
               c.updated_at AS "updatedAt"
        FROM chapters c
        WHERE c.book_id = :bookId
        ORDER BY c.chapter_number ASC, c.id ASC
        """, nativeQuery = true)
    List<AdminChapterSummaryRow> findAdminSummariesByBookId(@Param("bookId") UUID bookId);

    @Query(value = """
        SELECT c.id AS "id",
               c.chapter_number AS "chapterNumber"
        FROM chapters c
        WHERE c.book_id = :bookId
        ORDER BY c.chapter_number ASC, c.id ASC
        """, nativeQuery = true)
    List<ChapterOrderSlot> findOrderSlotsByBookId(@Param("bookId") UUID bookId);

    interface BookChapterCountRow {
        UUID getBookId();
        long getTotalCount();
        long getPublishedCount();
    }

    interface ChapterOrderSlot {
        UUID getId();
        int getChapterNumber();
    }

    interface AdminChapterSummaryRow {
        UUID getId();
        UUID getBookId();
        int getChapterNumber();
        String getChapterSlug();
        String getTitle();
        String getPublishStatus();
        Instant getFirstPublishedAt();
        long getContentBytes();
        Instant getCreatedAt();
        Instant getUpdatedAt();
    }
}
