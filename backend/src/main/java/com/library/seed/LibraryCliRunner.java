package com.library.seed;

import com.library.seed.ContentDtos.ValidatedBundle;
import com.library.seed.ContentSeedService.SeedResult;
import com.library.user.User;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * CLI Runner tách biệt hoàn toàn khỏi web startup (chỉ chạy với --spring.profiles.active=cli,...).
 * Các lệnh hỗ trợ: validate-content | seed-demo | seed-stress | create-admin
 */
@Component
@Profile("cli")
public class LibraryCliRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LibraryCliRunner.class);

    private final ContentValidationService validationService;
    private final ContentSeedService seedService;
    private final String command;
    private final String contentDir;

    public LibraryCliRunner(
        ContentValidationService validationService,
        ContentSeedService seedService,
        @Value("${app.command:}") String command,
        @Value("${app.content-dir:../content}") String contentDir
    ) {
        this.validationService = validationService;
        this.seedService = seedService;
        this.command = command;
        this.contentDir = contentDir;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException("Missing --app.command (validate-content | seed-demo | seed-stress | create-admin)");
        }
        Path dir = Path.of(contentDir).toAbsolutePath().normalize();

        switch (command) {
            case "validate-content" -> {
                ValidatedBundle b = validationService.validateAll(dir);
                log.info("validate-content PASSED: {} categories, {} books, {} chapters",
                    b.categories().size(), b.books().size(), b.chapters().size());
            }
            case "seed-demo" -> {
                SeedResult r = seedService.seedDemo(dir);
                log.info("seed-demo COMPLETED: created {} categories, {} books, {} chapters",
                    r.categoriesCreated(), r.booksCreated(), r.chaptersCreated());
            }
            case "seed-stress" -> {
                SeedResult r = seedService.seedStress();
                log.info("seed-stress COMPLETED: created {} books, {} chapters",
                    r.booksCreated(), r.chaptersCreated());
            }
            case "create-admin" -> {
                String email = System.getenv("ADMIN_EMAIL");
                String password = System.getenv("ADMIN_PASSWORD");
                User admin = seedService.createAdmin(email, password, "Quản trị viên");
                log.info("create-admin COMPLETED: id={}, email={}, role={}",
                    admin.getId(), admin.getEmail(), admin.getRole());
            }
            default -> throw new IllegalArgumentException("Unknown --app.command: " + command);
        }
    }
}
