package com.library.book;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookRepository extends JpaRepository<Book, UUID> {

    Optional<Book> findBySlug(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Book b where b.id = :id")
    Optional<Book> findByIdForUpdate(@Param("id") UUID id);

    @Query("select distinct b from Book b left join fetch b.categories where b.id = :id")
    Optional<Book> findByIdWithCategories(@Param("id") UUID id);

    @Query("select distinct b from Book b left join fetch b.categories where b.id in :ids")
    List<Book> findAllWithCategoriesByIdIn(@Param("ids") Collection<UUID> ids);
}
