package com.library.chapter;

import com.library.common.enums.PublishStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChapterRepository extends JpaRepository<Chapter, UUID> {
    List<Chapter> findByBookIdOrderByChapterNumberAsc(UUID bookId);
    Optional<Chapter> findByBookIdAndChapterSlug(UUID bookId, String chapterSlug);
    boolean existsByBookIdAndChapterNumber(UUID bookId, int chapterNumber);
    boolean existsByBookIdAndChapterSlug(UUID bookId, String chapterSlug);
    long countByBookIdAndPublishStatus(UUID bookId, PublishStatus status);

    @Query("select max(c.firstPublishedAt) from Chapter c where c.book.id = :bookId and c.publishStatus = :status")
    Optional<Instant> findMaxFirstPublishedAt(@Param("bookId") UUID bookId, @Param("status") PublishStatus status);
}
