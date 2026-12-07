package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.chapter.Chapter;
import com.library.chapter.ChapterRepository;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
 * Integration tests for Slice 08 — Reader Personalization:
 * - BR-03 / BR-17 role & ownership isolation
 * - BR-04 idempotent bookmarks (201 -> 200) & unpublished book block
 * - BR-12 reading history updates unconditionally (even jumping backwards ch2 -> ch1)
 * - BR-22 safe resume (READY -> CHAPTER_UNAVAILABLE -> BOOK_UNAVAILABLE) & history deletion preserves bookmarks
 * - BR-14 change password revokes other active sessions immediately
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReaderAccountIntegrationTest {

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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private HttpClient http;

    @BeforeEach
    void setUp() {
        http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
        jdbcTemplate.execute("DELETE FROM rate_limits");
    }

    @Test
    void readerProfilePasswordRevocationBookmarksHistoryAndBr22ResumeWorkEndToEnd() throws Exception {
        String readerEmail = "reader-s8-" + UUID.randomUUID() + "@example.com";
        userRepository.save(new User(null, readerEmail, passwordEncoder.encode("StrongPass#2026!"), "Độc giả A", UserRole.READER));
        AuthSession readerSession1 = login(readerEmail, "StrongPass#2026!", false);
        AuthSession readerSession2 = login(readerEmail, "StrongPass#2026!", false);

        String adminEmail = "admin-s8-" + UUID.randomUUID() + "@example.com";
        userRepository.save(new User(null, adminEmail, passwordEncoder.encode("StrongPass#2026!"), "Quản trị", UserRole.ADMIN));
        AuthSession adminSession = login(adminEmail, "StrongPass#2026!", true);

        // 1. RBAC: Guest 401, Admin 403 on /api/v1/account/**
        assertThat(sendJson("GET", "/api/v1/account/bookmarks", null, null, null).statusCode()).isEqualTo(401);
        assertThat(sendJson("GET", "/api/v1/account/bookmarks", null, adminSession.cookieHeader(), null).statusCode()).isEqualTo(403);

        // Setup published book + 2 published chapters + hidden book
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Category cat = categoryRepository.save(new Category(null, "S8 Cat " + suffix, "s8-cat-" + suffix, null));
        Book pubBook = new Book(null, "Sách Độc Giả " + suffix, "sach-doc-gia-" + suffix, "An Nhiên", BookLanguage.VI, "Mô tả");
        pubBook.setCategories(Set.of(cat));
        pubBook.setPublishStatus(PublishStatus.PUBLISHED);
        pubBook.setLatestChapterAt(Instant.now());
        pubBook = bookRepository.saveAndFlush(pubBook);

        Chapter ch1 = new Chapter(null, pubBook, 1, "chuong-1", "Chương 1", "Nội dung 1");
        ch1.setPublishStatus(PublishStatus.PUBLISHED);
        ch1.setFirstPublishedAt(Instant.now().minusSeconds(60));
        ch1 = chapterRepository.saveAndFlush(ch1);

        Chapter ch2 = new Chapter(null, pubBook, 2, "chuong-2", "Chương 2", "Nội dung 2");
        ch2.setPublishStatus(PublishStatus.PUBLISHED);
        ch2.setFirstPublishedAt(Instant.now());
        ch2 = chapterRepository.saveAndFlush(ch2);

        Book hiddenBook = new Book(null, "Sách Ẩn S8 " + suffix, "sach-an-s8-" + suffix, "Ẩn", BookLanguage.VI, "Ẩn");
        hiddenBook.setCategories(Set.of(cat));
        hiddenBook.setPublishStatus(PublishStatus.HIDDEN);
        hiddenBook = bookRepository.saveAndFlush(hiddenBook);

        // 2. Profile displayName update
        HttpResponse<String> profRes = sendJson("PATCH", "/api/v1/account/profile",
            Map.of("displayName", "Độc giả Minh Khôi"), readerSession1.cookieHeader(), readerSession1.csrfToken());
        assertThat(profRes.statusCode()).isEqualTo(200);
        assertThat(json(profRes).path("data").path("displayName").asString()).isEqualTo("Độc giả Minh Khôi");

        // 3. Bookmarks (BR-04 idempotent 201 -> 200; hidden book -> 404)
        assertThat(sendJson("POST", "/api/v1/account/bookmarks",
            Map.of("bookId", hiddenBook.getId().toString()), readerSession1.cookieHeader(), readerSession1.csrfToken()).statusCode())
            .isEqualTo(404);

        HttpResponse<String> bm1 = sendJson("POST", "/api/v1/account/bookmarks",
            Map.of("bookId", pubBook.getId().toString()), readerSession1.cookieHeader(), readerSession1.csrfToken());
        assertThat(bm1.statusCode()).isEqualTo(201);

        HttpResponse<String> bmDup = sendJson("POST", "/api/v1/account/bookmarks",
            Map.of("bookId", pubBook.getId().toString()), readerSession1.cookieHeader(), readerSession1.csrfToken());
        assertThat(bmDup.statusCode()).isEqualTo(200);
        assertThat(json(bmDup).path("data").path("shelf").asString()).isEqualTo("want_to_read");
        assertThat(sendJson("PATCH", "/api/v1/account/bookmarks/" + pubBook.getId() + "/shelf",
            Map.of("shelf", "completed"), readerSession1.cookieHeader(), readerSession1.csrfToken()).statusCode())
            .isEqualTo(204);
        assertThat(json(sendJson("GET", "/api/v1/account/bookmarks?shelf=completed", null,
            readerSession1.cookieHeader(), null)).path("data").get(0).path("bookId").asString())
            .isEqualTo(pubBook.getId().toString());
        assertThat(json(sendJson("GET", "/api/v1/account/bookmarks?shelf=want_to_read", null,
            readerSession1.cookieHeader(), null)).path("data").size()).isZero();

        // 4. Reading History BR-12: open ch2 then jump BACK to ch1 -> history stores ch1!
        HttpResponse<String> histCh2 = sendJson("PUT", "/api/v1/account/history/" + pubBook.getId(),
            Map.of("chapterId", ch2.getId().toString()), readerSession1.cookieHeader(), readerSession1.csrfToken());
        assertThat(histCh2.statusCode()).isEqualTo(200);
        assertThat(json(histCh2).path("data").path("lastChapterSlug").asString()).isEqualTo("chuong-2");

        HttpResponse<String> histCh1 = sendJson("PUT", "/api/v1/account/history/" + pubBook.getId(),
            Map.of("chapterId", ch1.getId().toString()), readerSession1.cookieHeader(), readerSession1.csrfToken());
        assertThat(histCh1.statusCode()).isEqualTo(200);
        assertThat(json(histCh1).path("data").path("lastChapterSlug").asString()).isEqualTo("chuong-1");
        assertThat(sendJson("PUT", "/api/v1/account/history/" + pubBook.getId(),
            Map.of("chapterId", ch1.getId().toString()), readerSession1.cookieHeader(), readerSession1.csrfToken()).statusCode())
            .isEqualTo(200);
        JsonNode insights = json(sendJson("PUT", "/api/v1/account/insights/goal", Map.of("target", 24),
            readerSession1.cookieHeader(), readerSession1.csrfToken())).path("data");
        assertThat(insights.path("streak").asInt()).isEqualTo(1);
        assertThat(insights.path("chaptersThisWeek").asInt()).isEqualTo(2);
        assertThat(insights.path("completedBooks").asInt()).isEqualTo(1);
        assertThat(insights.path("target").asInt()).isEqualTo(24);

        // 5. Resume BR-22: READY -> hide ch1 -> CHAPTER_UNAVAILABLE -> hide book -> BOOK_UNAVAILABLE
        HttpResponse<String> resumeReady = sendJson("GET", "/api/v1/account/history/" + pubBook.getId() + "/resume",
            null, readerSession1.cookieHeader(), null);
        assertThat(resumeReady.statusCode()).isEqualTo(200);
        assertThat(json(resumeReady).path("data").path("status").asString()).isEqualTo("READY");
        assertThat(json(resumeReady).path("data").path("redirectUrl").asString())
            .isEqualTo("/books/" + pubBook.getSlug() + "/chapters/chuong-1");

        ch1.setPublishStatus(PublishStatus.HIDDEN);
        chapterRepository.saveAndFlush(ch1);
        HttpResponse<String> resumeChUnavail = sendJson("GET", "/api/v1/account/history/" + pubBook.getId() + "/resume",
            null, readerSession1.cookieHeader(), null);
        assertThat(json(resumeChUnavail).path("data").path("status").asString()).isEqualTo("CHAPTER_UNAVAILABLE");
        assertThat(json(resumeChUnavail).path("data").path("redirectUrl").asString())
            .isEqualTo("/books/" + pubBook.getSlug());

        pubBook.setPublishStatus(PublishStatus.HIDDEN);
        bookRepository.saveAndFlush(pubBook);
        HttpResponse<String> resumeBookUnavail = sendJson("GET", "/api/v1/account/history/" + pubBook.getId() + "/resume",
            null, readerSession1.cookieHeader(), null);
        assertThat(json(resumeBookUnavail).path("data").path("status").asString()).isEqualTo("BOOK_UNAVAILABLE");
        assertThat(json(resumeBookUnavail).path("data").path("redirectUrl").asString()).isEqualTo("/books");

        // Delete history preserves bookmark (UF-09)
        assertThat(sendJson("DELETE", "/api/v1/account/history/" + pubBook.getId(),
            null, readerSession1.cookieHeader(), readerSession1.csrfToken()).statusCode()).isEqualTo(204);
        HttpResponse<String> bmAfterDelHist = sendJson("GET", "/api/v1/account/bookmarks",
            null, readerSession1.cookieHeader(), null);
        assertThat(json(bmAfterDelHist).path("data").size()).isEqualTo(1);

        // 6. Change password revokes BOTH session 1 and session 2 immediately (BR-14)
        HttpResponse<String> wrongPw = sendJson("POST", "/api/v1/account/password",
            Map.of("currentPassword", "WrongPass#2026!", "newPassword", "NewStrong#2026!"),
            readerSession1.cookieHeader(), readerSession1.csrfToken());
        assertThat(wrongPw.statusCode()).isEqualTo(401);

        HttpResponse<String> changePw = sendJson("POST", "/api/v1/account/password",
            Map.of("currentPassword", "StrongPass#2026!", "newPassword", "NewStrong#2026!"),
            readerSession1.cookieHeader(), readerSession1.csrfToken());
        assertThat(changePw.statusCode()).isEqualTo(204);

        // Session 2 (other device) is immediately rejected with 401!
        assertThat(sendJson("GET", "/api/v1/account/profile", null, readerSession2.cookieHeader(), null).statusCode())
            .isEqualTo(401);
        // Login with new password works cleanly
        AuthSession relogin = login(readerEmail, "NewStrong#2026!", false);
        assertThat(sendJson("GET", "/api/v1/account/profile", null, relogin.cookieHeader(), null).statusCode())
            .isEqualTo(200);
    }

    @Test
    void readerProgressAndHighlightsAreValidatedAndScopedToTheirOwner() throws Exception {
        String password = "StrongPass#2026!";
        String ownerEmail = "progress-" + UUID.randomUUID() + "@library.test";
        String otherEmail = "notes-" + UUID.randomUUID() + "@library.test";
        userRepository.save(new User(null, ownerEmail, passwordEncoder.encode(password), "Độc giả A", UserRole.READER));
        userRepository.save(new User(null, otherEmail, passwordEncoder.encode(password), "Độc giả B", UserRole.READER));
        AuthSession owner = login(ownerEmail, password, false);
        AuthSession secondDevice = login(ownerEmail, password, false);
        AuthSession other = login(otherEmail, password, false);

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryRepository.save(new Category(null, "Reader Pro " + suffix, "reader-pro-" + suffix, null));
        Book book = new Book(null, "Reader Pro " + suffix, "reader-pro-" + suffix, "An Nhiên", BookLanguage.VI, "Mô tả");
        book.setCategories(Set.of(category));
        book.setPublishStatus(PublishStatus.PUBLISHED);
        book = bookRepository.saveAndFlush(book);
        Chapter chapter = new Chapter(null, book, 1, "chuong-1", "Chương 1", "A🌻B\n\nNội dung");
        chapter.setPublishStatus(PublishStatus.PUBLISHED);
        chapter.setFirstPublishedAt(Instant.now());
        chapter = chapterRepository.saveAndFlush(chapter);

        String reading = "/api/v1/account/reading";
        String progress = reading + "/progress/" + chapter.getId();
        assertThat(sendJson("GET", progress, null, null, null).statusCode()).isEqualTo(401);
        assertThat(sendJson("PUT", progress, Map.of("percentage", 101), owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(422);
        assertThat(sendJson("PUT", progress, Map.of("percentage", 72), owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(200);
        assertThat(sendJson("PUT", progress, Map.of("percentage", 36), owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(200);
        assertThat(json(sendJson("GET", progress, null, secondDevice.cookieHeader(), null)).path("data").path("percentage").asInt()).isEqualTo(36);
        assertThat(json(sendJson("GET", progress, null, other.cookieHeader(), null)).path("data").path("percentage").asInt()).isZero();

        String notes = reading + "/notes";
        Map<String, Object> note = Map.of("chapterId", chapter.getId(), "startOffset", 1, "endOffset", 3, "quote", "🌻", "note", "Ghi chú riêng", "color", "green");
        Map<String, Object> mismatched = new HashMap<>(note);
        mismatched.put("quote", "AB");
        assertThat(sendJson("POST", notes, mismatched, owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(422);
        HttpResponse<String> created = sendJson("POST", notes, note, owner.cookieHeader(), owner.csrfToken());
        assertThat(created.statusCode()).isEqualTo(201);
        String noteId = json(created).path("data").path("id").asString();
        HttpResponse<String> ownerList = sendJson("GET", notes + "?chapterId=" + chapter.getId(), null, owner.cookieHeader(), null);
        assertThat(ownerList.headers().allValues("cache-control")).anyMatch(value -> value.contains("no-store"));
        assertThat(json(ownerList).path("data").get(0).path("note").asString()).isEqualTo("Ghi chú riêng");
        assertThat(json(sendJson("GET", notes, null, other.cookieHeader(), null)).path("data").size()).isZero();
        assertThat(sendJson("PATCH", notes + "/" + noteId, Map.of("note", "Khác", "color", "pink"), other.cookieHeader(), other.csrfToken()).statusCode()).isEqualTo(404);
        assertThat(sendJson("DELETE", notes + "/" + noteId, null, other.cookieHeader(), other.csrfToken()).statusCode()).isEqualTo(404);
        assertThat(sendJson("PATCH", notes + "/" + noteId, Map.of("note", "Sửa ghi chú", "color", "pink"), owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(200);

        chapter.setPublishStatus(PublishStatus.HIDDEN);
        chapterRepository.saveAndFlush(chapter);
        assertThat(sendJson("POST", notes, note, owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(404);
        assertThat(sendJson("PUT", progress, Map.of("percentage", 40), owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(404);
        assertThat(json(sendJson("GET", notes, null, owner.cookieHeader(), null)).path("data").get(0).path("chapterAvailable").asBoolean()).isFalse();
        assertThat(sendJson("DELETE", notes + "/" + noteId, null, owner.cookieHeader(), owner.csrfToken()).statusCode()).isEqualTo(204);
    }

    @Test
    void shouldRejectSecondConcurrentPasswordChangeWithSameCurrentPassword() throws Exception {
        String email = "race-reader@library.test";
        String initialPw = "InitialRace#2026!";
        String pwA = "WinnerPassA#2026!";
        String pwB = "WinnerPassB#2026!";
        userRepository.save(new User(null, email, passwordEncoder.encode(initialPw), "Race Reader", UserRole.READER));

        AuthSession s1 = login(email, initialPw, false);
        AuthSession s2 = login(email, initialPw, false);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return sendJson("POST", "/api/v1/account/password",
                    Map.of("currentPassword", initialPw, "newPassword", pwA),
                    s1.cookieHeader(), s1.csrfToken()).statusCode();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return sendJson("POST", "/api/v1/account/password",
                    Map.of("currentPassword", initialPw, "newPassword", pwB),
                    s2.cookieHeader(), s2.csrfToken()).statusCode();
            });
            ready.await();
            start.countDown();

            int code1 = f1.get();
            int code2 = f2.get();
            assertThat(List.of(code1, code2)).containsExactlyInAnyOrder(204, 401);

            String winningPw = (code1 == 204) ? pwA : pwB;
            String losingPw = (code1 == 204) ? pwB : pwA;

            User updated = userRepository.findByEmail(email).orElseThrow();
            assertThat(passwordEncoder.matches(winningPw, updated.getPasswordHash())).isTrue();
            assertThat(passwordEncoder.matches(losingPw, updated.getPasswordHash())).isFalse();
            assertThat(updated.getAuthRevision()).isEqualTo(1L);
        } finally {
            pool.shutdownNow();
        }
    }

    private AuthSession login(String email, String password, boolean adminOnly) throws Exception {
        Map<String, String> cookies = new HashMap<>();
        HttpResponse<String> csrf1Res = sendJson("GET", "/api/v1/auth/csrf", null, null, null);
        mergeCookies(cookies, csrf1Res);
        String csrf1 = json(csrf1Res).path("data").path("token").asString();

        String path = adminOnly ? "/api/v1/auth/admin/login" : "/api/v1/auth/login";
        HttpResponse<String> loginRes = sendJson("POST", path,
            Map.of("email", email, "password", password), formatCookies(cookies), csrf1);
        assertThat(loginRes.statusCode()).isEqualTo(200);
        mergeCookies(cookies, loginRes);

        HttpResponse<String> csrf2Res = sendJson("GET", "/api/v1/auth/csrf", null, formatCookies(cookies), null);
        mergeCookies(cookies, csrf2Res);
        String csrf2 = json(csrf2Res).path("data").path("token").asString();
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

    private record AuthSession(String cookieHeader, String csrfToken) {
    }
}
