package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.bookmark.Bookmark;
import com.library.bookmark.BookmarkId;
import com.library.bookmark.BookmarkRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.TextNormalizer;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import com.library.history.ReadingHistory;
import com.library.history.ReadingHistoryId;
import com.library.history.ReadingHistoryRepository;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Slice 01.4 — Xác minh Flyway V1-V3, Hibernate validate, và các ràng buộc PostgreSQL 16 (BR-08, 15, 22, 23).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PersistenceFoundationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private BookRepository bookRepository;
    @Autowired private ChapterRepository chapterRepository;
    @Autowired private BookmarkRepository bookmarkRepository;
    @Autowired private ReadingHistoryRepository readingHistoryRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void shouldVerifyAll10TablesAndVietnameseNormalizer() {
        Integer tableCount = jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*) FROM information_schema.tables
            WHERE table_schema = 'public'
              AND table_name IN (
                'users', 'categories', 'books', 'book_categories', 'chapters',
                'bookmarks', 'reading_histories',
                'spring_session', 'spring_session_attributes', 'rate_limits'
              )
            """,
            Integer.class
        );
        assertThat(tableCount).isEqualTo(10);
        assertThat(TextNormalizer.normalizeSearch("Dế Mèn Phiêu Lưu Ký — Đỗ Nam"))
            .isEqualTo("de men phieu luu ky — do nam");
        assertThat(TextNormalizer.toSlug("Dế Mèn Phiêu Lưu Ký"))
            .isEqualTo("de-men-phieu-luu-ky");
    }

    @Test
    void shouldEnforceCategoryRestrictAndHistoryCompositeSetNullAndChapterConstraints() {
        User reader = userRepository.saveAndFlush(
            new User(null, "Reader.Test@Example.com", "$argon2id$stub", "Độc giả Test", UserRole.READER)
        );
        assertThat(reader.getEmail()).isEqualTo("reader.test@example.com");

        Category cat = categoryRepository.saveAndFlush(
            new Category(null, "Thể loại Test " + UUID.randomUUID().toString().substring(0, 6), "tieu-thuyet-test", "Mô tả")
        );

        Book book = new Book(null, "Vườn chữ", "vuon-chu-test", "Minh An", BookLanguage.VI, "Mô tả ngắn");
        book.setCategories(Set.of(cat));
        book = bookRepository.saveAndFlush(book);

        // BR-15: Không được xóa thể loại đang có sách liên kết (ON DELETE RESTRICT)
        UUID catId = cat.getId();
        assertThatThrownBy(() -> {
            categoryRepository.deleteById(catId);
            categoryRepository.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);

        // BR-23 DB CHECK: Chương Published bắt buộc có first_published_at và nội dung không rỗng
        Chapter invalidPublished = new Chapter(null, book, 1, "chuong-1-invalid", "Chương 1", "Nội dung");
        invalidPublished.setPublishStatus(PublishStatus.PUBLISHED);
        assertThatThrownBy(() -> chapterRepository.saveAndFlush(invalidPublished))
            .isInstanceOf(DataIntegrityViolationException.class);

        // Tạo chương Published hợp lệ
        Chapter ch1 = new Chapter(null, book, 1, "chuong-1", "Chương 1", "Nội dung chương 1");
        ch1.setPublishStatus(PublishStatus.PUBLISHED);
        ch1.setFirstPublishedAt(Instant.now());
        ch1 = chapterRepository.saveAndFlush(ch1);

        // BR-08: Chặn trùng (book_id, chapter_number)
        Chapter dupNum = new Chapter(null, book, 1, "chuong-1-dup", "Chương trùng số", "Nội dung");
        assertThatThrownBy(() -> chapterRepository.saveAndFlush(dupNum))
            .isInstanceOf(DataIntegrityViolationException.class);

        // Lưu Bookmark & ReadingHistory trỏ tới ch1, sau đó kiểm tra cập nhật lastReadAt khi đổi chương (BR-12)
        bookmarkRepository.saveAndFlush(new Bookmark(reader.getId(), book.getId()));
        ReadingHistory history = new ReadingHistory(reader.getId(), book.getId(), ch1.getId());
        Instant oldTime = Instant.now().minusSeconds(3600);
        history.setLastReadAt(oldTime);
        history = readingHistoryRepository.saveAndFlush(history);

        Chapter ch2 = new Chapter(null, book, 2, "chuong-2", "Chương 2", "Nội dung chương 2");
        ch2.setPublishStatus(PublishStatus.PUBLISHED);
        ch2.setFirstPublishedAt(Instant.now());
        ch2 = chapterRepository.saveAndFlush(ch2);

        history.setLastChapterId(ch2.getId());
        history = readingHistoryRepository.saveAndFlush(history);
        assertThat(history.getLastReadAt()).isAfter(oldTime);

        // BR-22: Xóa cứng chương đang nằm trong lịch sử -> giữ bản ghi lịch sử nhưng đặt ONLY last_chapter_id = NULL
        chapterRepository.deleteById(ch2.getId());
        chapterRepository.flush();

        ReadingHistory afterDelete = readingHistoryRepository
            .findById(new ReadingHistoryId(reader.getId(), book.getId()))
            .orElseThrow();
        assertThat(afterDelete.getLastChapterId()).isNull();

        // BR-16: Xóa cứng sách -> cascade bookmark & reading_histories
        bookRepository.deleteById(book.getId());
        bookRepository.flush();
        assertThat(bookmarkRepository.existsById(new BookmarkId(reader.getId(), book.getId()))).isFalse();
        assertThat(readingHistoryRepository.existsById(new ReadingHistoryId(reader.getId(), book.getId()))).isFalse();
    }
}
