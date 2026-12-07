package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.bookmark.Bookmark;
import com.library.bookmark.BookmarkRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.enums.PublishStatus;
import com.library.history.ReadingHistory;
import com.library.history.ReadingHistoryRepository;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import com.library.user.UserStatus;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end integration tests for Slice 04 — Book CRUD, filtering/pagination,
 * BR-05/06/07/16/19/20/23, TwelveMonkeys cover upload/re-encode/serving/replacement,
 * HTTPS URL fallback, rate limiting, and cascade delete with post-commit cover cleanup.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BookMediaIntegrationTest {

    @TempDir
    static Path tempUploadDir;

    @DynamicPropertySource
    static void registerStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.storage.driver", () -> "local");
        registry.add("app.storage.local-dir", () -> tempUploadDir.toAbsolutePath().toString());
    }

    private static final byte[] OPAQUE_WEBP = Base64.getDecoder().decode(
        "UklGRh4AAABXRUJQVlA4TBEAAAAvAAAAAAfQ//73v/+BiOh/AAA="
    );

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private ChapterRepository chapterRepository;

    @Autowired
    private BookmarkRepository bookmarkRepository;

    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private HttpClient http;

    @BeforeEach
    void setUp() {
        http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
        jdbcTemplate.execute("DELETE FROM rate_limits");
    }

    @Test
    void rbacAndCsrfProtectAdminBookEndpoints() throws Exception {
        // Guest blocked (401)
        assertThat(sendJson("GET", "/api/v1/admin/books", null, null, null).statusCode()).isEqualTo(401);

        // Reader blocked (403)
        AuthSession reader = createAndLogin("book-reader-" + UUID.randomUUID() + "@example.com", UserRole.READER);
        assertThat(sendJson("GET", "/api/v1/admin/books", null, reader.cookieHeader(), null).statusCode())
            .isEqualTo(403);

        // Admin without CSRF blocked on POST (403 CSRF_INVALID)
        AuthSession admin = createAndLogin("book-admin-rbac-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        HttpResponse<String> noCsrf = sendJson("POST", "/api/v1/admin/books",
            Map.of("title", "No CSRF Book"), admin.cookieHeader(), null);
        assertThat(noCsrf.statusCode()).isEqualTo(403);
        assertThat(json(noCsrf).path("error").path("code").asString()).isEqualTo("CSRF_INVALID");

        // Admin GET succeeds with Cache-Control: no-store
        HttpResponse<String> listRes = sendJson("GET", "/api/v1/admin/books", null, admin.cookieHeader(), null);
        assertThat(listRes.statusCode()).isEqualTo(200);
        assertThat(listRes.headers().firstValue("cache-control").orElse("")).contains("no-store");
    }

    @Test
    void bookCrudDefaultsPartialPatchAutoSlugFilteringAndBr23PublishMatrixWorkEndToEnd() throws Exception {
        AuthSession admin = createAndLogin("book-crud-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        Category cat1 = categoryRepository.save(new Category(null, "Văn học " + suffix, "van-hoc-" + suffix, null));
        Category cat2 = categoryRepository.save(new Category(null, "Ký sự " + suffix, "ky-su-" + suffix, null));

        // 1. Create book with blank authorName -> defaults to "Khuyết danh" (BR-06), always Draft (BR-07), auto-slug
        Map<String, Object> createBody = new LinkedHashMap<>();
        createBody.put("title", "Dế Mèn Phiêu Lưu " + suffix);
        createBody.put("authorName", "   ");
        createBody.put("language", "vi");
        createBody.put("description", "Tác phẩm thử nghiệm kiểm tra CRUD sách.");
        createBody.put("categoryIds", List.of(cat1.getId().toString()));
        createBody.put("readingStatus", "completed");
        createBody.put("featured", true);
        createBody.put("sourceNote", "Nguồn miền công cộng");
        createBody.put("licenseInfo", "Public Domain");

        HttpResponse<String> createdRes = sendJson("POST", "/api/v1/admin/books", createBody,
            admin.cookieHeader(), admin.csrfToken());
        assertThat(createdRes.statusCode()).isEqualTo(201);
        JsonNode created = json(createdRes).path("data");
        UUID bookId = UUID.fromString(created.path("id").asString());
        String initialSlug = created.path("slug").asString();
        assertThat(initialSlug).isEqualTo("de-men-phieu-luu-" + suffix);
        assertThat(created.path("authorName").asString()).isEqualTo("Khuyết danh");
        assertThat(created.path("publishStatus").asString()).isEqualTo("draft");
        assertThat(created.path("readingStatus").asString()).isEqualTo("completed");
        assertThat(created.path("featured").asBoolean()).isTrue();
        assertThat(created.path("coverSource").asString()).isEqualTo("none");

        // 2. Partial PATCH with only title (NFD Vietnamese) preserves description, sourceNote, licenseInfo, categories & slug!
        String nfdTitle = Normalizer.normalize("Dế Mèn Bản Mới " + suffix, Normalizer.Form.NFD);
        HttpResponse<String> patchTitleRes = sendJson("PATCH", "/api/v1/admin/books/" + bookId,
            Map.of("title", nfdTitle), admin.cookieHeader(), admin.csrfToken());
        assertThat(patchTitleRes.statusCode()).isEqualTo(200);
        JsonNode patched = json(patchTitleRes).path("data");
        assertThat(patched.path("title").asString()).isEqualTo("Dế Mèn Bản Mới " + suffix);
        assertThat(patched.path("slug").asString()).isEqualTo(initialSlug); // stable slug (§2.3.1)
        assertThat(patched.path("description").asString()).isEqualTo("Tác phẩm thử nghiệm kiểm tra CRUD sách.");
        assertThat(patched.path("sourceNote").asString()).isEqualTo("Nguồn miền công cộng");
        assertThat(patched.path("licenseInfo").asString()).isEqualTo("Public Domain");
        assertThat(patched.path("categories").size()).isEqualTo(1);

        // 3. Partial PATCH updating categories & author & clearing sourceNote
        HttpResponse<String> patchMetaRes = sendJson("PATCH", "/api/v1/admin/books/" + bookId,
            Map.of(
                "authorName", "Tô Hoài",
                "categoryIds", List.of(cat1.getId().toString(), cat2.getId().toString()),
                "sourceNote", ""
            ),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(patchMetaRes.statusCode()).isEqualTo(200);
        JsonNode patchedMeta = json(patchMetaRes).path("data");
        assertThat(patchedMeta.path("authorName").asString()).isEqualTo("Tô Hoài");
        assertThat(patchedMeta.path("categories").size()).isEqualTo(2);
        assertThat(patchedMeta.path("sourceNote").isNull()).isTrue();
        assertThat(patchedMeta.path("licenseInfo").asString()).isEqualTo("Public Domain");

        // 4. BR-23: Cannot publish book with 0 published chapters
        HttpResponse<String> pubEmptyRes = sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(pubEmptyRes.statusCode()).isEqualTo(422);
        assertThat(json(pubEmptyRes).path("error").path("code").asString()).isEqualTo("BOOK_PUBLISH_REQUIRES_CHAPTER");

        // Add a DRAFT chapter -> still cannot publish
        Book bookEntity = bookRepository.findById(bookId).orElseThrow();
        Chapter draftCh = new Chapter(null, bookEntity, 1, "chuong-1", "Chương 1", "Nội dung nháp");
        draftCh.setPublishStatus(PublishStatus.DRAFT);
        chapterRepository.saveAndFlush(draftCh);

        HttpResponse<String> pubOnlyDraftRes = sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(pubOnlyDraftRes.statusCode()).isEqualTo(422);

        // Add a PUBLISHED chapter -> publish succeeds & sets latestChapterAt
        Instant chPublishedAt = Instant.parse("2026-11-15T10:00:00Z");
        Chapter pubCh = new Chapter(null, bookEntity, 2, "chuong-2", "Chương 2", "Nội dung công bố");
        pubCh.setPublishStatus(PublishStatus.PUBLISHED);
        pubCh.setFirstPublishedAt(chPublishedAt);
        chapterRepository.saveAndFlush(pubCh);

        HttpResponse<String> pubOkRes = sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(pubOkRes.statusCode()).isEqualTo(200);
        JsonNode pubBook = json(pubOkRes).path("data");
        assertThat(pubBook.path("publishStatus").asString()).isEqualTo("published");
        assertThat(pubBook.path("totalChapterCount").asLong()).isEqualTo(2L);
        assertThat(pubBook.path("publishedChapterCount").asLong()).isEqualTo(1L);
        assertThat(Instant.parse(pubBook.path("latestChapterAt").asString())).isEqualTo(chPublishedAt);

        // 5. Combined filtering (accent-insensitive q + category + publishStatus + readingStatus + featured)
        HttpResponse<String> filteredRes = sendJson(
            "GET",
            "/api/v1/admin/books?q=to%20hoai&category=" + cat2.getSlug()
                + "&publishStatus=published&readingStatus=completed&featured=true&page=1&pageSize=12",
            null,
            admin.cookieHeader(),
            null
        );
        assertThat(filteredRes.statusCode()).isEqualTo(200);
        JsonNode filteredJson = json(filteredRes);
        assertThat(filteredJson.path("data").size()).isEqualTo(1);
        assertThat(filteredJson.path("data").get(0).path("id").asString()).isEqualTo(bookId.toString());
        assertThat(filteredJson.path("pagination").path("totalItems").asLong()).isEqualTo(1L);

        // 5b. Pagination overflow guard: extreme page -> 422 (no negative int OFFSET), valid empty high page -> 200 empty
        HttpResponse<String> overflowPageRes = sendJson(
            "GET",
            "/api/v1/admin/books?page=200000000&pageSize=24",
            null,
            admin.cookieHeader(),
            null
        );
        assertThat(overflowPageRes.statusCode()).isEqualTo(422);

        HttpResponse<String> emptyHighPageRes = sendJson(
            "GET",
            "/api/v1/admin/books?page=9999&pageSize=12",
            null,
            admin.cookieHeader(),
            null
        );
        assertThat(emptyHighPageRes.statusCode()).isEqualTo(200);
        assertThat(json(emptyHighPageRes).path("data").size()).isZero();

        // 6. Concurrent auto-slug generation with identical titles -> all 3 succeed with unique suffixed slugs
        String concurrentTitle = "Trùng Tên Đồng Thời " + suffix;
        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch startGate = new CountDownLatch(1);
        try {
            List<Callable<HttpResponse<String>>> tasks = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                tasks.add(() -> {
                    startGate.await();
                    return sendJson(
                        "POST",
                        "/api/v1/admin/books",
                        Map.of(
                            "title", concurrentTitle,
                            "language", "vi",
                            "description", "Mô tả kiểm thử đồng thời",
                            "categoryIds", List.of(cat1.getId().toString())
                        ),
                        admin.cookieHeader(),
                        admin.csrfToken()
                    );
                });
            }
            List<Future<HttpResponse<String>>> futures = tasks.stream().map(pool::submit).toList();
            startGate.countDown();
            List<String> slugs = new ArrayList<>();
            for (Future<HttpResponse<String>> f : futures) {
                HttpResponse<String> r = f.get();
                assertThat(r.statusCode()).isEqualTo(201);
                slugs.add(json(r).path("data").path("slug").asString());
            }
            assertThat(slugs).containsExactlyInAnyOrder(
                "trung-ten-dong-thoi-" + suffix,
                "trung-ten-dong-thoi-" + suffix + "-2",
                "trung-ten-dong-thoi-" + suffix + "-3"
            );
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void coverUploadWebpReencodeUrlFallbackRateLimitAndBr16CascadeDeleteWorkEndToEnd() throws Exception {
        AuthSession admin = createAndLogin("book-media-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        User readerUser = createUser("book-cascade-reader-" + UUID.randomUUID() + "@example.com", UserRole.READER);
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Category cat = categoryRepository.save(new Category(null, "Truyện ngắn " + suffix, "truyen-ngan-" + suffix, null));

        // Create book
        HttpResponse<String> createdRes = sendJson("POST", "/api/v1/admin/books",
            Map.of(
                "title", "Sách Có Bìa " + suffix,
                "language", "en",
                "description", "Book for media upload, URL fallback, and BR-16 cascade test.",
                "categoryIds", List.of(cat.getId().toString())
            ),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(createdRes.statusCode()).isEqualTo(201);
        UUID bookId = UUID.fromString(json(createdRes).path("data").path("id").asString());

        // 1. Reject fake SVG uploaded as cover.jpg -> 415 UNSUPPORTED_MEDIA_TYPE
        HttpResponse<String> fakeUpload = sendMultipartCover(
            bookId,
            "fake.jpg",
            "image/jpeg",
            "<svg><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8),
            admin.cookieHeader(),
            admin.csrfToken()
        );
        assertThat(fakeUpload.statusCode()).isEqualTo(415);

        // 2. Upload real WebP -> decoded by TwelveMonkeys & re-encoded to clean JPEG
        HttpResponse<String> webpUpload = sendMultipartCover(
            bookId,
            "cover.webp",
            "image/webp",
            OPAQUE_WEBP,
            admin.cookieHeader(),
            admin.csrfToken()
        );
        assertThat(webpUpload.statusCode()).isEqualTo(200);
        String firstCoverUrl = json(webpUpload).path("data").path("coverImageUrl").asString();
        assertThat(firstCoverUrl).matches("^/api/v1/media/covers/[0-9a-f-]{36}\\.jpg$");
        assertThat(json(webpUpload).path("data").path("coverSource").asString()).isEqualTo("uploaded");

        // Guest can load uploaded cover via /api/v1/media/covers/{filename} with nosniff + immutable cache
        HttpResponse<byte[]> servedFirst = sendGetBytes(firstCoverUrl);
        assertThat(servedFirst.statusCode()).isEqualTo(200);
        assertThat(servedFirst.headers().firstValue("content-type").orElse("")).isEqualTo("image/jpeg");
        assertThat(servedFirst.headers().firstValue("x-content-type-options").orElse("")).isEqualTo("nosniff");
        assertThat(servedFirst.headers().firstValue("cache-control").orElse("")).contains("immutable");
        assertThat(servedFirst.body().length).isGreaterThan(50);

        // Public cover image still returns 200 even when browser sends an expired/revoked session cookie
        String revokedEmail = "book-revoked-session-" + UUID.randomUUID() + "@example.com";
        AuthSession staleSession = createAndLogin(revokedEmail, UserRole.READER);
        jdbcTemplate.update("UPDATE users SET auth_revision = auth_revision + 1 WHERE email = ?", revokedEmail);
        HttpResponse<byte[]> servedWithStaleCookie = sendGetBytesWithCookie(firstCoverUrl, staleSession.cookieHeader());
        assertThat(servedWithStaleCookie.statusCode()).isEqualTo(200);
        assertThat(servedWithStaleCookie.headers().firstValue("content-type").orElse("")).isEqualTo("image/jpeg");

        // Invalid filename / traversal attempt returns 404
        assertThat(sendGetBytes("/api/v1/media/covers/not-a-uuid.jpg").statusCode()).isEqualTo(404);

        // 3. Replace with transparent PNG -> stored as .png AND previous .jpg file is deleted from disk!
        byte[] alphaPng = createPngBytes(30, 45, true);
        HttpResponse<String> pngUpload = sendMultipartCover(
            bookId,
            "alpha.png",
            "image/png",
            alphaPng,
            admin.cookieHeader(),
            admin.csrfToken()
        );
        assertThat(pngUpload.statusCode()).isEqualTo(200);
        String secondCoverUrl = json(pngUpload).path("data").path("coverImageUrl").asString();
        assertThat(secondCoverUrl).matches("^/api/v1/media/covers/[0-9a-f-]{36}\\.png$");
        assertThat(sendGetBytes(secondCoverUrl).statusCode()).isEqualTo(200);
        assertThat(sendGetBytes(firstCoverUrl).statusCode()).isEqualTo(404);

        // 4. Reject non-HTTPS cover URL (EX-19) -> 422
        HttpResponse<String> httpUrlRes = sendJson("PUT", "/api/v1/admin/books/" + bookId + "/cover",
            Map.of("coverImageUrl", "http://example.com/cover.jpg"), admin.cookieHeader(), admin.csrfToken());
        assertThat(httpUrlRes.statusCode()).isEqualTo(422);

        HttpResponse<String> jsUrlRes = sendJson("PUT", "/api/v1/admin/books/" + bookId + "/cover",
            Map.of("coverImageUrl", "javascript:alert(1)"), admin.cookieHeader(), admin.csrfToken());
        assertThat(jsUrlRes.statusCode()).isEqualTo(422);

        // 5. Switch to valid HTTPS URL -> deletes previous uploaded PNG file on disk
        HttpResponse<String> httpsUrlRes = sendJson("PUT", "/api/v1/admin/books/" + bookId + "/cover",
            Map.of("coverImageUrl", "https://images.example.com/books/cover-1.jpg"),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(httpsUrlRes.statusCode()).isEqualTo(200);
        assertThat(json(httpsUrlRes).path("data").path("coverSource").asString()).isEqualTo("external_url");
        assertThat(sendGetBytes(secondCoverUrl).statusCode()).isEqualTo(404);

        // 6. Remove cover -> reverts to none (2:3 Fallback Cover)
        HttpResponse<String> removeCoverRes = sendJson("DELETE", "/api/v1/admin/books/" + bookId + "/cover",
            null, admin.cookieHeader(), admin.csrfToken());
        assertThat(removeCoverRes.statusCode()).isEqualTo(204);
        HttpResponse<String> afterRemove = sendJson("GET", "/api/v1/admin/books/" + bookId,
            null, admin.cookieHeader(), null);
        assertThat(json(afterRemove).path("data").path("coverSource").asString()).isEqualTo("none");
        assertThat(json(afterRemove).path("data").path("coverImageUrl").isNull()).isTrue();

        // 7. Re-upload cover + attach chapter, bookmark, and reading history -> verify BR-16 cascade delete + file cleanup
        HttpResponse<String> finalUpload = sendMultipartCover(
            bookId,
            "final.png",
            "image/png",
            createPngBytes(20, 30, false),
            admin.cookieHeader(),
            admin.csrfToken()
        );
        assertThat(finalUpload.statusCode()).isEqualTo(200);
        String finalCoverUrl = json(finalUpload).path("data").path("coverImageUrl").asString();
        assertThat(sendGetBytes(finalCoverUrl).statusCode()).isEqualTo(200);

        Book bookEntity = bookRepository.findById(bookId).orElseThrow();
        Chapter ch = new Chapter(null, bookEntity, 1, "chuong-1", "Chương 1", "Nội dung chương 1");
        ch.setPublishStatus(PublishStatus.PUBLISHED);
        ch.setFirstPublishedAt(Instant.now());
        ch = chapterRepository.saveAndFlush(ch);
        bookmarkRepository.saveAndFlush(new Bookmark(readerUser.getId(), bookId));
        readingHistoryRepository.saveAndFlush(new ReadingHistory(readerUser.getId(), bookId, ch.getId()));

        HttpResponse<String> deleteBookRes = sendJson("DELETE", "/api/v1/admin/books/" + bookId,
            null, admin.cookieHeader(), admin.csrfToken());
        assertThat(deleteBookRes.statusCode()).isEqualTo(204);

        assertThat(bookRepository.existsById(bookId)).isFalse();
        assertThat(chapterRepository.countByBookId(bookId)).isZero();
        assertThat(bookmarkRepository.existsById(new com.library.bookmark.BookmarkId(readerUser.getId(), bookId))).isFalse();
        assertThat(readingHistoryRepository.existsById(new com.library.history.ReadingHistoryId(readerUser.getId(), bookId))).isFalse();
        // Cover file deleted after DB commit!
        assertThat(sendGetBytes(finalCoverUrl).statusCode()).isEqualTo(404);
    }

    @Test
    void coverUploadEnforcesTenPerMinuteRateLimit() throws Exception {
        AuthSession admin = createAndLogin("book-ratelimit-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Category cat = categoryRepository.save(new Category(null, "RateCat " + suffix, "rate-cat-" + suffix, null));

        HttpResponse<String> createdRes = sendJson("POST", "/api/v1/admin/books",
            Map.of(
                "title", "Rate Limit Book " + suffix,
                "language", "vi",
                "description", "Testing upload rate limit 10/min.",
                "categoryIds", List.of(cat.getId().toString())
            ),
            admin.cookieHeader(), admin.csrfToken());
        UUID bookId = UUID.fromString(json(createdRes).path("data").path("id").asString());

        byte[] tinyPng = createPngBytes(10, 15, false);
        for (int i = 0; i < 10; i++) {
            HttpResponse<String> okRes = sendMultipartCover(
                bookId, "c" + i + ".png", "image/png", tinyPng, admin.cookieHeader(), admin.csrfToken()
            );
            assertThat(okRes.statusCode()).isEqualTo(200);
        }

        HttpResponse<String> limited = sendMultipartCover(
            bookId, "c11.png", "image/png", tinyPng, admin.cookieHeader(), admin.csrfToken()
        );
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.headers().firstValue("retry-after")).isPresent();
        assertThat(json(limited).path("error").path("code").asString()).isEqualTo("RATE_LIMIT_EXCEEDED");
    }

    private byte[] createPngBytes(int width, int height, boolean withAlpha) throws IOException {
        BufferedImage img = new BufferedImage(
            width,
            height,
            withAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB
        );
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(withAlpha ? new Color(49, 92, 76, 120) : new Color(49, 92, 76));
            g.fillRect(0, 0, width, height);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private User createUser(String email, UserRole role) {
        return userRepository.save(new User(
            null,
            email,
            passwordEncoder.encode("StrongPass#2026!"),
            "Test " + role.name(),
            role
        ));
    }

    @Test
    void previewsAndPublishesImportedChaptersAsOneBook() throws Exception {
        AuthSession admin = createAndLogin("import-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryRepository.save(new Category(null, "Nhập sách " + suffix, "nhap-sach-" + suffix, null));
        String content = "Chương 1\nMở đầu.\n\nChương 2\nKết thúc.";
        HttpResponse<String> preview = postImport("/preview", content, null, admin);
        assertThat(preview.statusCode()).isEqualTo(200);
        assertThat(json(preview).path("data").size()).isEqualTo(2);

        Map<String, Object> metadata = Map.of(
            "title", "Sách nhập " + suffix, "language", "vi", "description", "Mô tả",
            "categoryIds", List.of(category.getId())
        );
        HttpResponse<String> published = postImport("?publish=true", content, metadata, admin);
        assertThat(published.statusCode()).isEqualTo(201);
        JsonNode book = json(published).path("data");
        assertThat(book.path("publishStatus").asString()).isEqualTo("published");
        assertThat(chapterRepository.countByBookIdAndPublishStatus(
            UUID.fromString(book.path("id").asString()), PublishStatus.PUBLISHED)).isEqualTo(2);
    }

    private HttpResponse<String> postImport(String suffix, String content, Map<String, Object> metadata, AuthSession admin)
        throws Exception {
        String boundary = "LibraryImport" + UUID.randomUUID();
        String body = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"book.txt\""
            + "\r\nContent-Type: text/plain\r\n\r\n" + content + "\r\n";
        if (metadata != null) {
            body += "--" + boundary + "\r\nContent-Disposition: form-data; name=\"book\""
                + "\r\nContent-Type: application/json\r\n\r\n" + objectMapper.writeValueAsString(metadata) + "\r\n";
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/admin/books/import" + suffix))
            .header("Origin", "http://localhost:3000")
            .header("Cookie", admin.cookieHeader())
            .header("X-CSRF-TOKEN", admin.csrfToken())
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofString(body + "--" + boundary + "--\r\n", StandardCharsets.UTF_8))
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private AuthSession createAndLogin(String email, UserRole role) throws Exception {
        createUser(email, role);
        Map<String, String> cookies = new HashMap<>();

        HttpResponse<String> csrfRes = sendJson("GET", "/api/v1/auth/csrf", null, null, null);
        mergeCookies(cookies, csrfRes);
        String csrf1 = json(csrfRes).path("data").path("token").asString();

        String loginPath = role == UserRole.ADMIN ? "/api/v1/auth/admin/login" : "/api/v1/auth/login";
        HttpResponse<String> loginRes = sendJson("POST", loginPath,
            Map.of("email", email, "password", "StrongPass#2026!"), formatCookies(cookies), csrf1);
        assertThat(loginRes.statusCode()).isEqualTo(200);
        mergeCookies(cookies, loginRes);

        HttpResponse<String> csrfRes2 = sendJson("GET", "/api/v1/auth/csrf", null, formatCookies(cookies), null);
        mergeCookies(cookies, csrfRes2);
        String csrf2 = json(csrfRes2).path("data").path("token").asString();

        return new AuthSession(formatCookies(cookies), csrf2);
    }

    private HttpResponse<String> sendJson(
        String method,
        String path,
        Object body,
        String cookieHeader,
        String csrfToken
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + path))
            .header("Accept", "application/json")
            .header("Origin", "http://localhost:3000");

        if (cookieHeader != null && !cookieHeader.isBlank()) {
            builder.header("Cookie", cookieHeader);
        }
        if (csrfToken != null && !csrfToken.isBlank()) {
            builder.header("X-CSRF-TOKEN", csrfToken);
        }

        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }

        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sendMultipartCover(
        UUID bookId,
        String filename,
        String contentType,
        byte[] fileBytes,
        String cookieHeader,
        String csrfToken
    ) throws Exception {
        String boundary = "----LibraryTestBoundary" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
            .getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(fileBytes);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/v1/admin/books/" + bookId + "/cover"))
            .header("Accept", "application/json")
            .header("Origin", "http://localhost:3000")
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .PUT(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()));

        if (cookieHeader != null && !cookieHeader.isBlank()) {
            builder.header("Cookie", cookieHeader);
        }
        if (csrfToken != null && !csrfToken.isBlank()) {
            builder.header("X-CSRF-TOKEN", csrfToken);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<byte[]> sendGetBytes(String path) throws Exception {
        return sendGetBytesWithCookie(path, null);
    }

    private HttpResponse<byte[]> sendGetBytesWithCookie(String path, String cookieHeader) throws Exception {
        HttpRequest.Builder req = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + path))
            .GET();
        if (cookieHeader != null && !cookieHeader.isBlank()) {
            req.header("Cookie", cookieHeader);
        }
        return http.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private JsonNode json(HttpResponse<String> res) throws Exception {
        return objectMapper.readTree(res.body());
    }

    private void mergeCookies(Map<String, String> jar, HttpResponse<?> res) {
        for (String setCookie : res.headers().allValues("set-cookie")) {
            String pair = setCookie.split(";", 2)[0];
            int idx = pair.indexOf('=');
            if (idx > 0) {
                jar.put(pair.substring(0, idx).trim(), pair.substring(idx + 1).trim());
            }
        }
    }

    private String formatCookies(Map<String, String> jar) {
        return jar.entrySet().stream()
            .map(e -> e.getKey() + "=" + e.getValue())
            .reduce((a, b) -> a + "; " + b)
            .orElse("");
    }

    private record AuthSession(String cookieHeader, String csrfToken) {
    }
}
