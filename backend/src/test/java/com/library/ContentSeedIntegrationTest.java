package com.library;

import com.library.book.BookRepository;
import com.library.category.CategoryRepository;
import com.library.chapter.ChapterRepository;
import com.library.seed.ContentSeedService;
import com.library.seed.ContentSeedService.SeedResult;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ContentSeedIntegrationTest {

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
    }
}
