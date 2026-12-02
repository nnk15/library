package com.library.seed;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import com.library.common.enums.ReadingStatus;
import com.library.security.PasswordPolicyValidator;
import com.library.seed.ContentDtos.BookSeed;
import com.library.seed.ContentDtos.CategorySeed;
import com.library.seed.ContentDtos.ChapterSeed;
import com.library.seed.ContentDtos.ValidatedBundle;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ContentSeedService {

    private final ContentValidationService validationService;
    private final CategoryRepository categoryRepository;
    private final BookRepository bookRepository;
    private final ChapterRepository chapterRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyValidator passwordPolicyValidator;
    private final Validator validator;

    private final String appEnv;
    private final boolean allowStressSeed;
    private final String datasourceUrl;

    public ContentSeedService(
        ContentValidationService validationService,
        CategoryRepository categoryRepository,
        BookRepository bookRepository,
        ChapterRepository chapterRepository,
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        PasswordPolicyValidator passwordPolicyValidator,
        Validator validator,
        @Value("${app.env:local}") String appEnv,
        @Value("${app.seed.allow-stress:false}") boolean allowStressSeed,
        @Value("${spring.datasource.url:}") String datasourceUrl
    ) {
        this.validationService = validationService;
        this.categoryRepository = categoryRepository;
        this.bookRepository = bookRepository;
        this.chapterRepository = chapterRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicyValidator = passwordPolicyValidator;
        this.validator = validator;
        this.appEnv = appEnv;
        this.allowStressSeed = allowStressSeed;
        this.datasourceUrl = datasourceUrl;
    }

    public record SeedResult(int categoriesCreated, int booksCreated, int chaptersCreated) {
    }

    /**
     * Nạp dữ liệu Demo Bước 5 một cách idempotent (không ghi đè sách/thể loại Admin đã sửa).
     */
    @Transactional
    public SeedResult seedDemo(Path contentDir) throws IOException {
        ValidatedBundle bundle = validationService.validateAll(contentDir);
        int catsCreated = 0, booksCreated = 0, chapsCreated = 0;

        Map<String, Category> catMap = new HashMap<>();
        for (CategorySeed cs : bundle.categories()) {
            Optional<Category> existing = categoryRepository.findBySlug(cs.slug());
            if (existing.isPresent()) {
                catMap.put(cs.slug(), existing.get());
            } else {
                Category saved = categoryRepository.save(new Category(null, cs.name(), cs.slug(), cs.description()));
                catMap.put(cs.slug(), saved);
                catsCreated++;
            }
        }

        // Đảm bảo mọi first_published_at / latest_chapter_at luôn nằm trong quá khứ (không vượt thời điểm seed)
        Instant baseTime = Instant.now().minus(bundle.books().size() + 2L, ChronoUnit.DAYS);
        Map<String, Book> bookMap = new HashMap<>();
        int bookIndex = 0;
        for (BookSeed bs : bundle.books()) {
            bookIndex++;
            Optional<Book> existing = bookRepository.findBySlug(bs.slug());
            if (existing.isPresent()) {
                bookMap.put(bs.slug(), existing.get());
                continue;
            }
            Book book = new Book(
                null,
                bs.title(),
                bs.slug(),
                bs.authorName(),
                BookLanguage.fromDbValue(bs.language()),
                bs.description()
            );
            book.setCoverImageUrl(bs.coverImageUrl());
            book.setSourceNote(bs.sourceNote());
            book.setLicenseInfo(bs.licenseInfo());
            book.setReadingStatus(ReadingStatus.fromDbValue(bs.readingStatus()));
            book.setFeatured(bs.featured());
            // Luôn tạo ở trạng thái DRAFT trước (BR-23)
            book.setPublishStatus(PublishStatus.DRAFT);

            Set<Category> linked = new LinkedHashSet<>();
            for (String catSlug : bs.categories()) {
                linked.add(catMap.get(catSlug));
            }
            book.setCategories(linked);
            Book saved = bookRepository.save(book);
            bookMap.put(bs.slug(), saved);
            booksCreated++;

            // Nạp các chương thuộc cuốn sách vừa tạo
            int chapOffset = 0;
            for (ChapterSeed chs : bundle.chapters()) {
                if (!chs.bookSlug().equals(bs.slug())) continue;
                chapOffset++;
                Chapter chapter = new Chapter(null, saved, chs.chapterNumber(), chs.chapterSlug(), chs.title(), chs.content());
                PublishStatus targetStatus = PublishStatus.fromDbValue(chs.publishStatus());
                chapter.setPublishStatus(targetStatus);
                if (targetStatus == PublishStatus.PUBLISHED) {
                    chapter.setFirstPublishedAt(baseTime.plus(bookIndex, ChronoUnit.DAYS).plus(chapOffset, ChronoUnit.HOURS));
                }
                chapterRepository.save(chapter);
                chapsCreated++;
            }

            // Công bố sách & tính latest_chapter_at từ MAX(first_published_at) (BR-19 & BR-23)
            PublishStatus targetBookStatus = PublishStatus.fromDbValue(bs.publishStatus());
            Optional<Instant> latest = chapterRepository.findMaxFirstPublishedAt(saved.getId(), PublishStatus.PUBLISHED);
            saved.setLatestChapterAt(latest.orElse(null));
            if (targetBookStatus == PublishStatus.PUBLISHED && latest.isPresent()) {
                saved.setPublishStatus(PublishStatus.PUBLISHED);
            } else {
                saved.setPublishStatus(targetBookStatus == PublishStatus.PUBLISHED ? PublishStatus.DRAFT : targetBookStatus);
            }
            bookRepository.save(saved);
        }

        return new SeedResult(catsCreated, booksCreated, chapsCreated);
    }

    /**
     * Sinh bộ Stress-Test 100 sách (73 Published, 14 Draft, 13 Hidden) & 497 chương (stress-001 có 200 chương).
     * Cấm tuyệt đối chạy trên Production.
     */
    @Transactional
    public SeedResult seedStress() {
        if ("prod".equalsIgnoreCase(appEnv) || "production".equalsIgnoreCase(appEnv)) {
            throw new IllegalStateException("FORBIDDEN: seed-stress is permanently disabled in Production.");
        }
        if (!allowStressSeed) {
            throw new IllegalStateException("seed-stress requires ALLOW_STRESS_SEED=true.");
        }
        String lowerUrl = datasourceUrl == null ? "" : datasourceUrl.toLowerCase(Locale.ROOT);
        if (!lowerUrl.contains("stress") && !lowerUrl.contains("test")) {
            throw new IllegalStateException("seed-stress only runs against an isolated stress/test database URL.");
        }

        List<Category> categories = categoryRepository.findAll();
        if (categories.isEmpty()) {
            throw new IllegalStateException("Run seed-demo (or seed categories) before seed-stress.");
        }

        int booksCreated = 0, chapsCreated = 0;
        Instant base = Instant.now().minus(120, ChronoUnit.DAYS);

        for (int i = 1; i <= 100; i++) {
            String slug = String.format("stress-%03d", i);
            if (bookRepository.existsBySlug(slug)) continue;

            PublishStatus bookStatus = i <= 73 ? PublishStatus.PUBLISHED : (i <= 87 ? PublishStatus.DRAFT : PublishStatus.HIDDEN);
            BookLanguage lang = (i % 3 == 0) ? BookLanguage.EN : BookLanguage.VI;
            String title = i == 2
                ? "Tiêu đề kiểm thử rất dài để kiểm tra cắt dòng 2 dòng trên Book Card và tràn khung trên màn hình 320px"
                : String.format("Tác phẩm Stress #%03d — Tiếng Việt có dấu", i);

            Book book = new Book(
                null,
                title,
                slug,
                (i % 10 == 0) ? "Khuyết danh" : "Tác giả Stress " + ((i % 7) + 1),
                lang,
                "Mô tả sinh tự động phục vụ kiểm thử phân trang (73 sách = 7 trang, trang cuối 1 sách) và ngoại lệ UI."
            );
            book.setReadingStatus(ReadingStatus.values()[i % 3]);
            book.setFeatured(i <= 8);
            book.setPublishStatus(PublishStatus.DRAFT);
            book.setCategories(Set.of(categories.get((i - 1) % categories.size())));
            Book saved = bookRepository.save(book);
            booksCreated++;

            int chapterCount = (i == 1) ? 200 : 3;
            for (int c = 1; c <= chapterCount; c++) {
                String content = (i == 1 && c == 1)
                    ? "Chuỗi kiểm thử XSS vô hại: <b>Văn bản</b> & <script>alert('xss')</script> phải hiển thị dạng chữ thuần.\n\nĐoạn thứ hai bình thường."
                    : "Nội dung giả lập chương " + c + " của " + slug + ".\n\nĐoạn thứ hai phục vụ kiểm thử phân trang mục lục.";
                Chapter ch = new Chapter(null, saved, c, "chuong-" + c, "Chương " + c, content);
                PublishStatus chStatus = (bookStatus == PublishStatus.PUBLISHED) ? PublishStatus.PUBLISHED : PublishStatus.DRAFT;
                ch.setPublishStatus(chStatus);
                if (chStatus == PublishStatus.PUBLISHED) {
                    ch.setFirstPublishedAt(base.plus(i, ChronoUnit.DAYS).plus(c, ChronoUnit.MINUTES));
                }
                chapterRepository.save(ch);
                chapsCreated++;
            }

            Optional<Instant> latest = chapterRepository.findMaxFirstPublishedAt(saved.getId(), PublishStatus.PUBLISHED);
            saved.setLatestChapterAt(latest.orElse(null));
            saved.setPublishStatus(bookStatus);
            bookRepository.save(saved);
        }

        return new SeedResult(0, booksCreated, chapsCreated);
    }

    /**
     * Khởi tạo tài khoản Admin an toàn qua CLI (không tự nâng quyền tài khoản Reader có sẵn).
     * Dùng đúng quy tắc @Email (như LoginRequest) và PasswordPolicyValidator (BR-02).
     */
    @Transactional
    public User createAdmin(String rawEmail, String rawPassword, String displayName) {
        String email = User.normalizeEmail(rawEmail);
        if (email == null || !validator.validate(new AdminEmailCheck(email)).isEmpty()) {
            throw new IllegalArgumentException("Invalid admin email format: must satisfy login @Email validation.");
        }
        List<String> passwordErrors = passwordPolicyValidator.validate(rawPassword, email);
        if (!passwordErrors.isEmpty()) {
            throw new IllegalArgumentException("Invalid admin password: " + String.join(" ", passwordErrors));
        }

        Optional<User> existing = userRepository.findByEmail(email);
        if (existing.isPresent()) {
            User u = existing.get();
            if (u.getRole() != UserRole.ADMIN) {
                throw new IllegalStateException("Refusing to elevate existing READER account to ADMIN: " + email);
            }
            return u;
        }

        String hash = passwordEncoder.encode(rawPassword);
        String name = (displayName == null || displayName.isBlank()) ? "Quản trị viên" : displayName.trim();
        return userRepository.save(new User(null, email, hash, name, UserRole.ADMIN));
    }

    private record AdminEmailCheck(
        @NotBlank
        @Email
        @Size(max = 254)
        String email
    ) {
    }
}
