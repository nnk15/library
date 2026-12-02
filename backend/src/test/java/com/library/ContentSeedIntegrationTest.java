package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.category.CategoryRepository;
import com.library.chapter.ChapterRepository;
import com.library.seed.ContentSeedService;
import com.library.seed.ContentSeedService.SeedResult;
import com.library.seed.ContentValidationService;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ContentSeedIntegrationTest {

    @Autowired private ContentValidationService validationService;
    @Autowired private ContentSeedService seedService;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private BookRepository bookRepository;
    @Autowired private ChapterRepository chapterRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void shouldValidateAndSeedDemoIdempotentlyAndCreateAdminSafely() throws Exception {
        Path contentDir = Path.of("../content").toAbsolutePath().normalize();

        // Run 1: nạp đủ 12 thể loại, 12 sách, 36 chương
        SeedResult first = seedService.seedDemo(contentDir);
        assertThat(first.categoriesCreated()).isEqualTo(12);
        assertThat(first.booksCreated()).isEqualTo(12);
        assertThat(first.chaptersCreated()).isEqualTo(36);
        assertThat(categoryRepository.count()).isEqualTo(12);
        assertThat(bookRepository.count()).isEqualTo(12);
        assertThat(chapterRepository.count()).isEqualTo(36);

        // Không được có timestamp công bố nằm trong tương lai
        Instant now = Instant.now();
        for (Book b : bookRepository.findAll()) {
            assertThat(b.getLatestChapterAt()).isNotNull();
            assertThat(b.getLatestChapterAt()).isBeforeOrEqualTo(now);
        }

        // Run 2: idempotent — không tạo trùng, không ghi đè
        SeedResult second = seedService.seedDemo(contentDir);
        assertThat(second.categoriesCreated()).isZero();
        assertThat(second.booksCreated()).isZero();
        assertThat(second.chaptersCreated()).isZero();

        // create-admin dùng Argon2id & từ chối nâng quyền Reader
        User admin = seedService.createAdmin("Admin@Library.Test", "StrongPass123!", "Admin Chính");
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.getPasswordHash()).startsWith("$argon2id$");
        assertThat(passwordEncoder.matches("StrongPass123!", admin.getPasswordHash())).isTrue();

        userRepository.saveAndFlush(new User(null, "reader@library.test", passwordEncoder.encode("ReaderPass123!"), "Reader", UserRole.READER));
        assertThatThrownBy(() -> seedService.createAdmin("reader@library.test", "NewPass123!", "Hack"))
            .isInstanceOf(IllegalStateException.class);

        // create-admin phải từ chối email sai định dạng @Email (như form login) và mật khẩu yếu (BR-02)
        assertThatThrownBy(() -> seedService.createAdmin("admin@", "StrongPass123!", "Bad Email"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("@Email");
        assertThatThrownBy(() -> seedService.createAdmin("weakadmin@library.test", "12345678", "Weak Pw"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("password");
    }

    @Test
    void shouldRejectBooksWithBlankTitleOrMissingLanguage(@TempDir Path tempDir) throws Exception {
        Path sourceDir = Path.of("../content").toAbsolutePath().normalize();
        Files.createDirectories(tempDir.resolve("demo"));
        Files.createDirectories(tempDir.resolve("system"));
        Files.copy(sourceDir.resolve("categories.json"), tempDir.resolve("categories.json"));
        Files.copy(sourceDir.resolve("demo/chapters.json"), tempDir.resolve("demo/chapters.json"));
        Files.copy(sourceDir.resolve("system/pages-and-copy.json"), tempDir.resolve("system/pages-and-copy.json"));
        Files.copy(sourceDir.resolve("rights-register.json"), tempDir.resolve("rights-register.json"));

        String badBooks = """
            [
              {
                "demo_code": "D01",
                "title": "   ",
                "slug": "vuon-chu",
                "author_name": "Minh An",
                "categories": ["tieu-thuyet"],
                "description": "Mô tả",
                "reading_status": "completed",
                "publish_status": "published",
                "is_featured": true
              },
              {
                "demo_code": "D02",
                "title": "%s",
                "slug": "sach-qua-dai",
                "author_name": "Minh An",
                "language": "vi",
                "categories": ["tieu-thuyet"],
                "description": "Mô tả",
                "reading_status": "completed",
                "publish_status": "draft",
                "is_featured": false
              }
            ]
            """.formatted("A".repeat(256));
        Files.writeString(tempDir.resolve("demo/books.json"), badBooks, StandardCharsets.UTF_8);

        assertThatThrownBy(() -> validationService.validateAll(tempDir))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DV-03: Missing or blank book title")
            .hasMessageContaining("DV-03: Book title exceeds 255 chars")
            .hasMessageContaining("DV-08");
    }

    @Test
    void shouldRejectCaseInsensitiveDuplicateCategoriesAndDraftChapterWithNullContent(@TempDir Path tempDir) throws Exception {
        Path sourceDir = Path.of("../content").toAbsolutePath().normalize();
        Files.createDirectories(tempDir.resolve("demo"));
        Files.createDirectories(tempDir.resolve("system"));
        Files.copy(sourceDir.resolve("demo/books.json"), tempDir.resolve("demo/books.json"));
        Files.copy(sourceDir.resolve("system/pages-and-copy.json"), tempDir.resolve("system/pages-and-copy.json"));
        Files.copy(sourceDir.resolve("rights-register.json"), tempDir.resolve("rights-register.json"));

        // Hai thể loại khác slug nhưng trùng tên không phân biệt hoa/thường (vi phạm uq_categories_lower_name)
        String dupCategories = """
            [
              { "slug": "tieu-thuyet", "name": "Tiểu thuyết", "description": "A" },
              { "slug": "tieu-thuyet-2", "name": "TIỂU THUYẾT", "description": "B" }
            ]
            """;
        Files.writeString(tempDir.resolve("categories.json"), dupCategories, StandardCharsets.UTF_8);

        // Chương Draft bị thiếu trường content (null -> vi phạm chapters.content NOT NULL)
        String nullContentDraft = """
            [
              {
                "book_slug": "vuon-chu-ben-song",
                "chapter_number": 1,
                "chapter_slug": "chuong-1-nhap",
                "title": "Chương 1 nháp",
                "publish_status": "draft"
              }
            ]
            """;
        Files.writeString(tempDir.resolve("demo/chapters.json"), nullContentDraft, StandardCharsets.UTF_8);

        assertThatThrownBy(() -> validationService.validateAll(tempDir))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("DV-02: Duplicate category name")
            .hasMessageContaining("DV-11: Missing chapter content");
    }
}
