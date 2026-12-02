package com.library.category;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    Optional<Category> findBySlug(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, UUID id);

    @Query("select count(c) > 0 from Category c where lower(c.name) = lower(:name)")
    boolean existsByNameIgnoreCase(@Param("name") String name);

    @Query("select count(c) > 0 from Category c where lower(c.name) = lower(:name) and c.id <> :id")
    boolean existsByNameIgnoreCaseAndIdNot(@Param("name") String name, @Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.id = :id")
    Optional<Category> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "SELECT COUNT(*) FROM book_categories WHERE category_id = :categoryId", nativeQuery = true)
    long countLinkedBooks(@Param("categoryId") UUID categoryId);

    @Query(value = """
        SELECT c.id AS "id",
               c.name AS "name",
               c.slug AS "slug",
               c.description AS "description",
               COUNT(b.id) AS "publishedBookCount"
        FROM categories c
        LEFT JOIN book_categories bc ON bc.category_id = c.id
        LEFT JOIN books b ON b.id = bc.book_id AND b.publish_status = 'published'
        GROUP BY c.id, c.name, c.slug, c.description
        ORDER BY LOWER(c.name) ASC, c.id ASC
        """, nativeQuery = true)
    List<PublicCategoryRow> findAllPublicWithCounts();

    @Query(value = """
        SELECT c.id AS "id",
               c.name AS "name",
               c.slug AS "slug",
               c.description AS "description",
               COUNT(bc.book_id) AS "bookCount",
               c.created_at AS "createdAt",
               c.updated_at AS "updatedAt"
        FROM categories c
        LEFT JOIN book_categories bc ON bc.category_id = c.id
        GROUP BY c.id, c.name, c.slug, c.description, c.created_at, c.updated_at
        ORDER BY LOWER(c.name) ASC, c.id ASC
        """, nativeQuery = true)
    List<AdminCategoryRow> findAllAdminWithCounts();

    interface PublicCategoryRow {
        UUID getId();
        String getName();
        String getSlug();
        String getDescription();
        long getPublishedBookCount();
    }

    interface AdminCategoryRow {
        UUID getId();
        String getName();
        String getSlug();
        String getDescription();
        long getBookCount();
        Instant getCreatedAt();
        Instant getUpdatedAt();
    }
}
