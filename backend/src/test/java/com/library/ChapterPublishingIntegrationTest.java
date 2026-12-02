package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.ChapterService;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import com.library.history.ReadingHistory;
import com.library.history.ReadingHistoryId;
import com.library.history.ReadingHistoryRepository;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end PostgreSQL 16 integration tests for Slice 05 — Chapter & Publishing:
 * - RBAC & CSRF protection on /api/v1/admin/books/{bookId}/chapters/**
 * - Plain text UTF-8 NFC/LF normalization & 512 KiB limit (BR-20)
 * - Unique chapter_number per book (409, BR-08/EX-14) & immutable chapter_slug (§2.3.1)
 * - 3-step JdbcTemplate reorder (up/down) preserving id & chapter_slug + boundary 422
 * - BR-19 latest_chapter_at rules (draft no-op, first publish bump, edit typo no-op, hide recompute, republish keeps firstPublishedAt)
 * - BR-23 auto-hide Published book when last Published chapter is hidden or deleted
 * - BR-22 ON DELETE SET NULL preserving reading_histories row on chapter deletion
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ChapterPublishingIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private BookRepository bookRepository;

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
    void chapterCrudReorderBr19Br22AndBr23AutoHideWorkEndToEnd() throws Exception {
        AuthSession admin = createAndLogin("ch-admin-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        AuthSession reader = createAndLogin("ch-reader-" + UUID.randomUUID() + "@example.com", UserRole.READER);
        User readerEntity = userRepository.findByEmail(reader.email()).orElseThrow();
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        Category cat = categoryRepository.save(new Category(null, "Thể loại Ch " + suffix, "tl-ch-" + suffix, null));
        Book book = new Book(null, "Sách Thử Chương " + suffix, "sach-thu-chuong-" + suffix, "Minh An", BookLanguage.VI, "Mô tả sách");
        book.setCategories(Set.of(cat));
        book = bookRepository.saveAndFlush(book);
        UUID bookId = book.getId();

        // 1. RBAC & CSRF checks
        assertThat(sendJson("GET", "/api/v1/admin/books/" + bookId + "/chapters", null, null, null).statusCode())
            .isEqualTo(401);
        assertThat(sendJson("GET", "/api/v1/admin/books/" + bookId + "/chapters", null, reader.cookieHeader(), null).statusCode())
            .isEqualTo(403);
        assertThat(sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("title", "No CSRF", "content", "abc"), admin.cookieHeader(), null).statusCode())
            .isEqualTo(403);

        // 2. Reject content > 512 KiB -> 422
        String oversized = "x".repeat(ChapterService.MAX_CONTENT_BYTES + 1);
        HttpResponse<String> tooBigRes = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("title", "Chương quá lớn", "content", oversized), admin.cookieHeader(), admin.csrfToken());
        assertThat(tooBigRes.statusCode()).isEqualTo(422);

        // 3. Create Chapter 1 (Draft with empty content allowed, CRLF normalized) -> does not update book.latestChapterAt
        HttpResponse<String> ch1Res = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("chapterNumber", 1, "title", "Chương 1: Khởi đầu", "content", ""),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(ch1Res.statusCode()).isEqualTo(201);
        JsonNode ch1 = json(ch1Res).path("data");
        UUID ch1Id = UUID.fromString(ch1.path("id").asString());
        String ch1Slug = ch1.path("chapterSlug").asString();
        assertThat(ch1.path("publishStatus").asString()).isEqualTo("draft");
        assertThat(bookRepository.findById(bookId).orElseThrow().getLatestChapterAt()).isNull();

        // Duplicate chapterNumber -> 409 CHAPTER_NUMBER_CONFLICT (BR-08 / EX-14)
        HttpResponse<String> dupNumRes = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("chapterNumber", 1, "title", "Chương trùng số", "content", "abc"),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(dupNumRes.statusCode()).isEqualTo(409);
        assertThat(json(dupNumRes).path("error").path("code").asString()).isEqualTo("CHAPTER_NUMBER_CONFLICT");

        // Cannot publish chapter with empty content -> 422 (BR-23)
        HttpResponse<String> pubEmptyCh = sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(pubEmptyCh.statusCode()).isEqualTo(422);

        // Partial PATCH updates content (CRLF -> LF) without changing title or chapterSlug
        HttpResponse<String> patchCh1 = sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id,
            Map.of("content", "Đoạn 1.\r\n\r\nĐoạn 2."),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(patchCh1.statusCode()).isEqualTo(200);
        assertThat(json(patchCh1).path("data").path("title").asString()).isEqualTo("Chương 1: Khởi đầu");
        assertThat(json(patchCh1).path("data").path("chapterSlug").asString()).isEqualTo(ch1Slug);
        assertThat(json(patchCh1).path("data").path("content").asString()).isEqualTo("Đoạn 1.\n\nĐoạn 2.");

        // 4. Create Chapter 2 (auto chapterNumber = 2)
        HttpResponse<String> ch2Res = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("title", "Chương 2: Lên đường", "content", "Nội dung chương hai."),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(ch2Res.statusCode()).isEqualTo(201);
        JsonNode ch2 = json(ch2Res).path("data");
        UUID ch2Id = UUID.fromString(ch2.path("id").asString());
        String ch2Slug = ch2.path("chapterSlug").asString();
        assertThat(ch2.path("chapterNumber").asInt()).isEqualTo(2);

        // 5. Reorder Chapter 2 UP -> swaps numbers (ch2->1, ch1->2) while preserving chapterSlug!
        HttpResponse<String> reorderUp = sendJson("POST",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch2Id + "/reorder",
            Map.of("direction", "up"), admin.cookieHeader(), admin.csrfToken());
        assertThat(reorderUp.statusCode()).isEqualTo(200);
        JsonNode ordered = json(reorderUp).path("data");
        assertThat(ordered.size()).isEqualTo(2);
        assertThat(ordered.get(0).path("id").asString()).isEqualTo(ch2Id.toString());
        assertThat(ordered.get(0).path("chapterNumber").asInt()).isEqualTo(1);
        assertThat(ordered.get(0).path("chapterSlug").asString()).isEqualTo(ch2Slug);
        assertThat(ordered.get(1).path("id").asString()).isEqualTo(ch1Id.toString());
        assertThat(ordered.get(1).path("chapterNumber").asInt()).isEqualTo(2);
        assertThat(ordered.get(1).path("chapterSlug").asString()).isEqualTo(ch1Slug);

        // Boundary reorder UP on first chapter -> 422 REORDER_BOUNDARY
        HttpResponse<String> boundaryRes = sendJson("POST",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch2Id + "/reorder",
            Map.of("direction", "up"), admin.cookieHeader(), admin.csrfToken());
        assertThat(boundaryRes.statusCode()).isEqualTo(422);

        // 6. Publish ch1, publish book, then publish ch2 -> verify BR-19 latestChapterAt rules
        HttpResponse<String> pubCh1 = sendJson("PATCH",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(pubCh1.statusCode()).isEqualTo(200);
        Instant ch1FirstPub = Instant.parse(json(pubCh1).path("data").path("chapter").path("firstPublishedAt").asString());
        assertThat(Instant.parse(json(pubCh1).path("data").path("bookLatestChapterAt").asString())).isEqualTo(ch1FirstPub);

        HttpResponse<String> pubBook = sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(pubBook.statusCode()).isEqualTo(200);

        Thread.sleep(20); // Ensure distinct timestamps
        HttpResponse<String> pubCh2 = sendJson("PATCH",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch2Id + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(pubCh2.statusCode()).isEqualTo(200);
        Instant ch2FirstPub = Instant.parse(json(pubCh2).path("data").path("chapter").path("firstPublishedAt").asString());
        assertThat(ch2FirstPub).isAfter(ch1FirstPub);
        assertThat(Instant.parse(json(pubCh2).path("data").path("bookLatestChapterAt").asString())).isEqualTo(ch2FirstPub);

        // Edit typo in published ch1 -> BR-19: latestChapterAt & firstPublishedAt unchanged!
        HttpResponse<String> typoEdit = sendJson("PATCH",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id,
            Map.of("content", "Đoạn 1 đã sửa chính tả."), admin.cookieHeader(), admin.csrfToken());
        assertThat(typoEdit.statusCode()).isEqualTo(200);
        assertThat(Instant.parse(json(typoEdit).path("data").path("firstPublishedAt").asString())).isEqualTo(ch1FirstPub);
        assertThat(bookRepository.findById(bookId).orElseThrow().getLatestChapterAt()).isEqualTo(ch2FirstPub);

        // Hide ch2 -> book stays published (ch1 still published), latestChapterAt recomputes back to ch1FirstPub!
        HttpResponse<String> hideCh2 = sendJson("PATCH",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch2Id + "/status",
            Map.of("publishStatus", "hidden"), admin.cookieHeader(), admin.csrfToken());
        assertThat(hideCh2.statusCode()).isEqualTo(200);
        assertThat(json(hideCh2).path("data").path("bookAutoHidden").asBoolean()).isFalse();
        assertThat(json(hideCh2).path("data").path("bookPublishStatus").asString()).isEqualTo("published");
        assertThat(Instant.parse(json(hideCh2).path("data").path("bookLatestChapterAt").asString())).isEqualTo(ch1FirstPub);

        // Republish ch2 -> BR-19: preserves original ch2FirstPub (does not assign new Instant.now())
        HttpResponse<String> repubCh2 = sendJson("PATCH",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch2Id + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        assertThat(repubCh2.statusCode()).isEqualTo(200);
        assertThat(Instant.parse(json(repubCh2).path("data").path("chapter").path("firstPublishedAt").asString()))
            .isEqualTo(ch2FirstPub);

        // Hide ch2 again, then hide ch1 (last published chapter!) -> BR-23 auto-hides the book!
        sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/chapters/" + ch2Id + "/status",
            Map.of("publishStatus", "hidden"), admin.cookieHeader(), admin.csrfToken());
        HttpResponse<String> hideLastCh = sendJson("PATCH",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id + "/status",
            Map.of("publishStatus", "hidden"), admin.cookieHeader(), admin.csrfToken());
        assertThat(hideLastCh.statusCode()).isEqualTo(200);
        assertThat(json(hideLastCh).path("data").path("bookAutoHidden").asBoolean()).isTrue();
        assertThat(json(hideLastCh).path("data").path("bookPublishStatus").asString()).isEqualTo("hidden");
        assertThat(json(hideLastCh).path("data").path("bookLatestChapterAt").isNull()).isTrue();

        // 7. Re-publish ch1 & book, attach Reader ReadingHistory to ch1, then DELETE ch1 ->
        // BR-22 preserves ReadingHistory with last_chapter_id = NULL AND BR-23 auto-hides book!
        sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());
        sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/status",
            Map.of("publishStatus", "published"), admin.cookieHeader(), admin.csrfToken());

        readingHistoryRepository.saveAndFlush(new ReadingHistory(readerEntity.getId(), bookId, ch1Id));

        HttpResponse<String> delCh1 = sendJson("DELETE",
            "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id,
            null, admin.cookieHeader(), admin.csrfToken());
        assertThat(delCh1.statusCode()).isEqualTo(204);

        Book afterDel = bookRepository.findById(bookId).orElseThrow();
        assertThat(afterDel.getPublishStatus()).isEqualTo(PublishStatus.HIDDEN);
        assertThat(afterDel.getLatestChapterAt()).isNull();

        ReadingHistory preservedHistory = readingHistoryRepository
            .findById(new ReadingHistoryId(readerEntity.getId(), bookId))
            .orElseThrow();
        assertThat(preservedHistory.getLastChapterId()).isNull();
    }

    @Test
    void shouldEnforceMaxChapterNumberAndReorderAtCeilingWithoutOverflow() throws Exception {
        AuthSession admin = createAndLogin("admin-ch-max@library.test", UserRole.ADMIN);

        Category cat = categoryRepository.save(new Category(null, "Truyện ngắn Max", "truyen-ngan-max", null));
        Book book = new Book(null, "Sách Max Chapter", "sach-max-chapter", "Tác giả", BookLanguage.VI, "Mô tả");
        book.setCategories(Set.of(cat));
        UUID bookId = bookRepository.saveAndFlush(book).getId();

        // 1. Creating chapter with Integer.MAX_VALUE (2147483647) MUST fail 422 (matching frontend schema ceiling)
        HttpResponse<String> createMaxInt = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("chapterNumber", Integer.MAX_VALUE, "title", "Quá trần", "content", "Nội dung"),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(createMaxInt.statusCode()).isEqualTo(422);

        // 2. Creating chapters at 1 and 2147483646 (Integer.MAX_VALUE - 1) succeeds
        HttpResponse<String> ch1Res = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("chapterNumber", 1, "title", "Chương đầu", "content", "Nội dung 1"),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(ch1Res.statusCode()).isEqualTo(201);
        UUID ch1Id = UUID.fromString(json(ch1Res).path("data").path("id").asString());

        HttpResponse<String> chMaxRes = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("chapterNumber", Integer.MAX_VALUE - 1, "title", "Chương cuối trần", "content", "Nội dung cuối"),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(chMaxRes.statusCode()).isEqualTo(201);
        UUID chMaxId = UUID.fromString(json(chMaxRes).path("data").path("id").asString());

        // 3. Patching chapterNumber to Integer.MAX_VALUE MUST fail 422
        HttpResponse<String> patchMaxInt = sendJson("PATCH", "/api/v1/admin/books/" + bookId + "/chapters/" + ch1Id,
            Map.of("chapterNumber", Integer.MAX_VALUE),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(patchMaxInt.statusCode()).isEqualTo(422);

        // 4. Auto-increment when max == 2147483646 MUST fail 422 instead of creating 2147483647
        HttpResponse<String> autoNextRes = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters",
            Map.of("title", "Vượt trần auto", "content", "Nội dung"),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(autoNextRes.statusCode()).isEqualTo(422);

        // 5. Reordering chapter at 2147483646 UP succeeds cleanly via lightweight slot query using temp slot 2147483647!
        HttpResponse<String> reorderRes = sendJson("POST", "/api/v1/admin/books/" + bookId + "/chapters/" + chMaxId + "/reorder",
            Map.of("direction", "up"),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(reorderRes.statusCode()).isEqualTo(200);
        JsonNode list = json(reorderRes).path("data");
        assertThat(list.get(0).path("id").asString()).isEqualTo(chMaxId.toString());
        assertThat(list.get(0).path("chapterNumber").asInt()).isEqualTo(1);
        assertThat(list.get(1).path("id").asString()).isEqualTo(ch1Id.toString());
        assertThat(list.get(1).path("chapterNumber").asInt()).isEqualTo(Integer.MAX_VALUE - 1);
    }

    private AuthSession createAndLogin(String email, UserRole role) throws Exception {
        userRepository.save(new User(
            null, email, passwordEncoder.encode("StrongPass#2026!"), "User " + role.name(), role
        ));
        Map<String, String> cookies = new HashMap<>();

        HttpResponse<String> csrf1Res = sendJson("GET", "/api/v1/auth/csrf", null, null, null);
        mergeCookies(cookies, csrf1Res);
        String csrf1 = json(csrf1Res).path("data").path("token").asString();

        String path = role == UserRole.ADMIN ? "/api/v1/auth/admin/login" : "/api/v1/auth/login";
        HttpResponse<String> loginRes = sendJson("POST", path,
            Map.of("email", email, "password", "StrongPass#2026!"), formatCookies(cookies), csrf1);
        assertThat(loginRes.statusCode()).isEqualTo(200);
        mergeCookies(cookies, loginRes);

        HttpResponse<String> csrf2Res = sendJson("GET", "/api/v1/auth/csrf", null, formatCookies(cookies), null);
        mergeCookies(cookies, csrf2Res);
        String csrf2 = json(csrf2Res).path("data").path("token").asString();

        return new AuthSession(email, formatCookies(cookies), csrf2);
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
        if (cookieHeader != null && !cookieHeader.isBlank()) builder.header("Cookie", cookieHeader);
        if (csrfToken != null && !csrfToken.isBlank()) builder.header("X-CSRF-TOKEN", csrfToken);
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> res) throws Exception {
        return objectMapper.readTree(res.body());
    }

    private void mergeCookies(Map<String, String> jar, HttpResponse<?> res) {
        for (String setCookie : res.headers().allValues("set-cookie")) {
            String pair = setCookie.split(";", 2)[0];
            int idx = pair.indexOf('=');
            if (idx > 0) jar.put(pair.substring(0, idx).trim(), pair.substring(idx + 1).trim());
        }
    }

    private String formatCookies(Map<String, String> jar) {
        return jar.entrySet().stream()
            .map(e -> e.getKey() + "=" + e.getValue())
            .reduce((a, b) -> a + "; " + b)
            .orElse("");
    }

    private record AuthSession(String email, String cookieHeader, String csrfToken) {
    }
}
