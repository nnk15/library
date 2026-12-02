package com.library;

import com.library.book.Book;
import com.library.book.BookRepository;
import com.library.category.Category;
import com.library.category.CategoryRepository;
import com.library.common.enums.BookLanguage;
import com.library.common.enums.PublishStatus;
import com.library.common.enums.ReadingStatus;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import com.library.user.UserStatus;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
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
 * End-to-end integration tests for Slice 03 Category CRUD, Public Category listing,
 * RBAC/CSRF protection, automatic & stable slug rules (§2.3.1), and BR-15 delete protection.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CategoryCrudIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private BookRepository bookRepository;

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
    void rbacAndCsrfProtectAdminCategoryEndpointsWhilePublicListingIsOpen() throws Exception {
        // Guest can read public categories (200)
        HttpResponse<String> publicRes = sendRequest("GET", "/api/v1/categories", null, null, null);
        assertThat(publicRes.statusCode()).isEqualTo(200);
        assertThat(json(publicRes).path("data").isArray()).isTrue();

        // Guest blocked from admin categories (401)
        assertThat(sendRequest("GET", "/api/v1/admin/categories", null, null, null).statusCode())
            .isEqualTo(401);

        // Reader blocked from admin categories (403)
        AuthSession readerSession = createAndLogin("cat-reader-" + UUID.randomUUID() + "@example.com", UserRole.READER);
        assertThat(sendRequest("GET", "/api/v1/admin/categories", null, readerSession.cookieHeader(), null).statusCode())
            .isEqualTo(403);
        assertThat(sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", "Forbidden Cat"), readerSession.cookieHeader(), readerSession.csrfToken()).statusCode())
            .isEqualTo(403);

        // Admin without CSRF token gets 403 CSRF_INVALID on POST
        AuthSession adminSession = createAndLogin("cat-admin-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        HttpResponse<String> noCsrf = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", "No Csrf Cat"), adminSession.cookieHeader(), null);
        assertThat(noCsrf.statusCode()).isEqualTo(403);
        assertThat(json(noCsrf).path("error").path("code").asString()).isEqualTo("CSRF_INVALID");
    }

    @Test
    void adminCrudAutoSlugSuffixStableSlugAndBr15DeleteProtectionWorkEndToEnd() throws Exception {
        AuthSession admin = createAndLogin("cat-crud-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        // 1. Validation failures -> 422
        HttpResponse<String> blankName = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", "   ", "slug", "valid-slug"), admin.cookieHeader(), admin.csrfToken());
        assertThat(blankName.statusCode()).isEqualTo(422);

        HttpResponse<String> badSlug = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", "Valid Name " + suffix, "slug", "Bad Slug!"), admin.cookieHeader(), admin.csrfToken());
        assertThat(badSlug.statusCode()).isEqualTo(422);
        assertThat(json(badSlug).path("error").path("fields").has("slug")).isTrue();

        // 2. Create with blank slug -> auto-generates Vietnamese ASCII slug
        String baseName = "Thơ ca đương đại " + suffix;
        String expectedSlug = "tho-ca-duong-dai-" + suffix;
        HttpResponse<String> createdRes = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", "  " + baseName + "  ", "description", "Tuyển tập thơ hiện đại."),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(createdRes.statusCode()).isEqualTo(201);
        JsonNode created = json(createdRes).path("data");
        UUID categoryId = UUID.fromString(created.path("id").asString());
        assertThat(created.path("name").asString()).isEqualTo(baseName);
        assertThat(created.path("slug").asString()).isEqualTo(expectedSlug);
        assertThat(created.path("description").asString()).isEqualTo("Tuyển tập thơ hiện đại.");
        assertThat(created.path("bookCount").asLong()).isZero();

        // 3. Duplicate name (case-insensitive) -> 409 CATEGORY_NAME_CONFLICT
        HttpResponse<String> dupName = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", baseName.toUpperCase()), admin.cookieHeader(), admin.csrfToken());
        assertThat(dupName.statusCode()).isEqualTo(409);
        assertThat(json(dupName).path("error").path("code").asString()).isEqualTo("CATEGORY_NAME_CONFLICT");

        // 4. Explicit duplicate slug -> 409 CATEGORY_SLUG_CONFLICT
        HttpResponse<String> dupSlug = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", "Khác tên " + suffix, "slug", expectedSlug), admin.cookieHeader(), admin.csrfToken());
        assertThat(dupSlug.statusCode()).isEqualTo(409);
        assertThat(json(dupSlug).path("error").path("code").asString()).isEqualTo("CATEGORY_SLUG_CONFLICT");

        // 5. Different name producing same ASCII base slug (blank slug) -> auto suffix "-2" (§2.3.1)
        String collidingName = "Thơ Ca Dương Đại " + suffix; // "dương" vs "đương" -> same slug!
        HttpResponse<String> autoSuffixRes = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", collidingName), admin.cookieHeader(), admin.csrfToken());
        assertThat(autoSuffixRes.statusCode()).isEqualTo(201);
        JsonNode secondCat = json(autoSuffixRes).path("data");
        UUID secondCatId = UUID.fromString(secondCat.path("id").asString());
        assertThat(secondCat.path("slug").asString()).isEqualTo(expectedSlug + "-2");

        // 6. PATCH name without slug -> keeps original slug stable (§2.3.1)
        String renamed = "Thơ Việt hiện đại " + suffix;
        Map<String, Object> patchKeepSlug = new HashMap<>();
        patchKeepSlug.put("name", renamed);
        patchKeepSlug.put("description", "Mô tả đã cập nhật.");
        HttpResponse<String> patchedRes = sendRequest("PATCH", "/api/v1/admin/categories/" + categoryId,
            patchKeepSlug, admin.cookieHeader(), admin.csrfToken());
        assertThat(patchedRes.statusCode()).isEqualTo(200);
        assertThat(json(patchedRes).path("data").path("name").asString()).isEqualTo(renamed);
        assertThat(json(patchedRes).path("data").path("slug").asString()).isEqualTo(expectedSlug);

        // 7. Link 1 DRAFT book + 1 PUBLISHED book -> Public counts 1, Admin counts 2
        Category persistedCat = categoryRepository.findById(categoryId).orElseThrow();
        Book draftBookEntity = new Book(
            null, "Sách Nháp " + suffix, "sach-nhap-" + suffix, "Tác giả", BookLanguage.VI, "Mô tả nháp"
        );
        draftBookEntity.setReadingStatus(ReadingStatus.ONGOING);
        draftBookEntity.setPublishStatus(PublishStatus.DRAFT);
        draftBookEntity.setCategories(Set.of(persistedCat));
        Book draftBook = bookRepository.saveAndFlush(draftBookEntity);

        Book pubBookEntity = new Book(
            null, "Sách Công Bố " + suffix, "sach-cong-bo-" + suffix, "Tác giả", BookLanguage.VI, "Mô tả công bố"
        );
        pubBookEntity.setReadingStatus(ReadingStatus.COMPLETED);
        pubBookEntity.setPublishStatus(PublishStatus.PUBLISHED);
        pubBookEntity.setCategories(Set.of(persistedCat));
        Book pubBook = bookRepository.saveAndFlush(pubBookEntity);

        HttpResponse<String> publicList = sendRequest("GET", "/api/v1/categories", null, null, null);
        assertThat(publicList.statusCode()).isEqualTo(200);
        JsonNode publicCatNode = findById(json(publicList).path("data"), categoryId.toString());
        assertThat(publicCatNode).isNotNull();
        assertThat(publicCatNode.path("publishedBookCount").asLong()).isEqualTo(1L);

        HttpResponse<String> adminList = sendRequest("GET", "/api/v1/admin/categories", null, admin.cookieHeader(), null);
        assertThat(adminList.statusCode()).isEqualTo(200);
        JsonNode adminCatNode = findById(json(adminList).path("data"), categoryId.toString());
        assertThat(adminCatNode).isNotNull();
        assertThat(adminCatNode.path("bookCount").asLong()).isEqualTo(2L);

        HttpResponse<String> adminDetail = sendRequest("GET", "/api/v1/admin/categories/" + categoryId, null, admin.cookieHeader(), null);
        assertThat(adminDetail.statusCode()).isEqualTo(200);
        assertThat(json(adminDetail).path("data").path("bookCount").asLong()).isEqualTo(2L);

        // 8. BR-15: Delete blocked with 409 CATEGORY_IN_USE while ANY book (published OR draft) is linked
        HttpResponse<String> blockedDelete1 = sendRequest("DELETE", "/api/v1/admin/categories/" + categoryId,
            null, admin.cookieHeader(), admin.csrfToken());
        assertThat(blockedDelete1.statusCode()).isEqualTo(409);
        assertThat(json(blockedDelete1).path("error").path("code").asString()).isEqualTo("CATEGORY_IN_USE");

        // Remove only the published book -> still linked to draft book -> MUST STILL return 409
        bookRepository.delete(pubBook);
        bookRepository.flush();
        HttpResponse<String> blockedDeleteDraft = sendRequest("DELETE", "/api/v1/admin/categories/" + categoryId,
            null, admin.cookieHeader(), admin.csrfToken());
        assertThat(blockedDeleteDraft.statusCode()).isEqualTo(409);
        assertThat(json(blockedDeleteDraft).path("error").path("code").asString()).isEqualTo("CATEGORY_IN_USE");

        // 9. Remove remaining draft book -> DELETE succeeds (204) and GET returns 404
        bookRepository.delete(draftBook);
        bookRepository.flush();
        HttpResponse<String> deleteOk = sendRequest("DELETE", "/api/v1/admin/categories/" + categoryId,
            null, admin.cookieHeader(), admin.csrfToken());
        assertThat(deleteOk.statusCode()).isEqualTo(204);

        HttpResponse<String> afterDelete = sendRequest("GET", "/api/v1/admin/categories/" + categoryId,
            null, admin.cookieHeader(), null);
        assertThat(afterDelete.statusCode()).isEqualTo(404);

        // Clean up second category via DELETE
        assertThat(sendRequest("DELETE", "/api/v1/admin/categories/" + secondCatId,
            null, admin.cookieHeader(), admin.csrfToken()).statusCode()).isEqualTo(204);
    }

    @Test
    void partialPatchPreservesOmittedFieldsAndSupportsDescriptionOnlyAndExplicitClear() throws Exception {
        AuthSession admin = createAndLogin("cat-patch-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        HttpResponse<String> createdRes = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", "Hồi ký " + suffix, "description", "Mô tả ban đầu được bảo toàn."),
            admin.cookieHeader(), admin.csrfToken());
        assertThat(createdRes.statusCode()).isEqualTo(201);
        UUID id = UUID.fromString(json(createdRes).path("data").path("id").asString());
        String originalSlug = json(createdRes).path("data").path("slug").asString();

        // 1. PATCH with ONLY name -> preserves existing description AND existing slug
        HttpResponse<String> nameOnlyRes = sendRequest("PATCH", "/api/v1/admin/categories/" + id,
            Map.of("name", "Hồi ký cải biên " + suffix), admin.cookieHeader(), admin.csrfToken());
        assertThat(nameOnlyRes.statusCode()).isEqualTo(200);
        JsonNode afterNameOnly = json(nameOnlyRes).path("data");
        assertThat(afterNameOnly.path("name").asString()).isEqualTo("Hồi ký cải biên " + suffix);
        assertThat(afterNameOnly.path("slug").asString()).isEqualTo(originalSlug);
        assertThat(afterNameOnly.path("description").asString()).isEqualTo("Mô tả ban đầu được bảo toàn.");

        // 2. PATCH with ONLY description (no name) -> 200 OK, preserves existing name & slug
        HttpResponse<String> descOnlyRes = sendRequest("PATCH", "/api/v1/admin/categories/" + id,
            Map.of("description", "Mô tả mới cập nhật riêng."), admin.cookieHeader(), admin.csrfToken());
        assertThat(descOnlyRes.statusCode()).isEqualTo(200);
        JsonNode afterDescOnly = json(descOnlyRes).path("data");
        assertThat(afterDescOnly.path("name").asString()).isEqualTo("Hồi ký cải biên " + suffix);
        assertThat(afterDescOnly.path("slug").asString()).isEqualTo(originalSlug);
        assertThat(afterDescOnly.path("description").asString()).isEqualTo("Mô tả mới cập nhật riêng.");

        // 3. PATCH with explicit blank description -> clears description to null
        HttpResponse<String> clearDescRes = sendRequest("PATCH", "/api/v1/admin/categories/" + id,
            Map.of("description", ""), admin.cookieHeader(), admin.csrfToken());
        assertThat(clearDescRes.statusCode()).isEqualTo(200);
        assertThat(json(clearDescRes).path("data").path("description").isNull()).isTrue();

        // 4. PATCH with explicit blank name -> 422 VALIDATION_ERROR
        HttpResponse<String> blankNameRes = sendRequest("PATCH", "/api/v1/admin/categories/" + id,
            Map.of("name", "   "), admin.cookieHeader(), admin.csrfToken());
        assertThat(blankNameRes.statusCode()).isEqualTo(422);

        // Clean up
        assertThat(sendRequest("DELETE", "/api/v1/admin/categories/" + id,
            null, admin.cookieHeader(), admin.csrfToken()).statusCode()).isEqualTo(204);
    }

    @Test
    void unicodeNfcAndNfd100CharNamesAreHandledEquivalently() throws Exception {
        AuthSession admin = createAndLogin("cat-nfc-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        String suffix = UUID.randomUUID().toString().substring(0, 6);

        // Exact 100 NFC characters (93x 'ế' + '-' + 6-char suffix = 100), whose NFD form is 286 UTF-16 code units!
        String nfc100 = "ế".repeat(93) + "-" + suffix;
        String nfd100 = Normalizer.normalize(nfc100, Normalizer.Form.NFD);
        assertThat(nfc100.length()).isEqualTo(100);
        assertThat(nfd100.length()).isGreaterThan(200);

        // NFD form of 100 NFC chars MUST succeed (201) and be stored normalized as NFC
        HttpResponse<String> createdRes = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", nfd100), admin.cookieHeader(), admin.csrfToken());
        assertThat(createdRes.statusCode()).isEqualTo(201);
        JsonNode created = json(createdRes).path("data");
        assertThat(created.path("name").asString()).isEqualTo(nfc100);
        UUID id = UUID.fromString(created.path("id").asString());

        // Sending equivalent NFC form collides as duplicate name (409)
        HttpResponse<String> dupNfc = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", nfc100), admin.cookieHeader(), admin.csrfToken());
        assertThat(dupNfc.statusCode()).isEqualTo(409);

        // 101 NFC chars (in NFD) MUST fail with 422 VALIDATION_ERROR
        String nfd101 = Normalizer.normalize("ế".repeat(94) + "-" + suffix, Normalizer.Form.NFD);
        HttpResponse<String> tooLong = sendRequest("POST", "/api/v1/admin/categories",
            Map.of("name", nfd101), admin.cookieHeader(), admin.csrfToken());
        assertThat(tooLong.statusCode()).isEqualTo(422);
        assertThat(json(tooLong).path("error").path("fields").has("name")).isTrue();

        assertThat(sendRequest("DELETE", "/api/v1/admin/categories/" + id,
            null, admin.cookieHeader(), admin.csrfToken()).statusCode()).isEqualTo(204);
    }

    @Test
    void concurrentAutoSlugCreationRetriesCleanlyWithoutSpurious409() throws Exception {
        AuthSession admin = createAndLogin("cat-conc-" + UUID.randomUUID() + "@example.com", UserRole.ADMIN);
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String baseSlug = "duong-doi-" + suffix;

        // 3 distinct Vietnamese names that all normalize to the same base ASCII slug
        List<String> names = List.of(
            "Đường Đời " + suffix,
            "Dương Đời " + suffix,
            "Dưỡng Đời " + suffix
        );

        CountDownLatch ready = new CountDownLatch(names.size());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(names.size());

        try {
            List<Future<HttpResponse<String>>> futures = new ArrayList<>();
            for (String catName : names) {
                Callable<HttpResponse<String>> task = () -> {
                    ready.countDown();
                    start.await();
                    return sendRequest("POST", "/api/v1/admin/categories",
                        Map.of("name", catName), admin.cookieHeader(), admin.csrfToken());
                };
                futures.add(pool.submit(task));
            }

            ready.await();
            start.countDown();

            Set<String> slugs = new HashSet<>();
            List<String> createdIds = new ArrayList<>();
            for (Future<HttpResponse<String>> future : futures) {
                HttpResponse<String> res = future.get();
                assertThat(res.statusCode()).as("Concurrent auto-slug creation should succeed 201: %s", res.body())
                    .isEqualTo(201);
                JsonNode data = json(res).path("data");
                slugs.add(data.path("slug").asString());
                createdIds.add(data.path("id").asString());
            }

            assertThat(slugs).containsExactlyInAnyOrder(baseSlug, baseSlug + "-2", baseSlug + "-3");

            for (String id : createdIds) {
                assertThat(sendRequest("DELETE", "/api/v1/admin/categories/" + id,
                    null, admin.cookieHeader(), admin.csrfToken()).statusCode()).isEqualTo(204);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private AuthSession createAndLogin(String email, UserRole role) throws Exception {
        User user = new User(null, email, passwordEncoder.encode("CategoryTest!2026"), "Cat Tester", role);
        user.setStatus(UserStatus.ACTIVE);
        userRepository.saveAndFlush(user);

        HttpResponse<String> csrfRes = sendRequest("GET", "/api/v1/auth/csrf", null, null, null);
        String preToken = json(csrfRes).path("data").path("token").asString();
        String preCookie = "library_session=" + extractSessionCookie(csrfRes);

        String loginPath = role == UserRole.ADMIN ? "/api/v1/auth/admin/login" : "/api/v1/auth/login";
        HttpResponse<String> loginRes = sendRequest("POST", loginPath,
            Map.of("email", email, "password", "CategoryTest!2026"), preCookie, preToken);
        assertThat(loginRes.statusCode()).isEqualTo(200);
        String sessionCookie = "library_session=" + extractSessionCookie(loginRes);

        HttpResponse<String> postCsrfRes = sendRequest("GET", "/api/v1/auth/csrf", null, sessionCookie, null);
        String postToken = json(postCsrfRes).path("data").path("token").asString();
        return new AuthSession(sessionCookie, postToken);
    }

    private HttpResponse<String> sendRequest(
        String method,
        String path,
        Object body,
        String cookieHeader,
        String csrfToken
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + path));

        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        } else if ("POST".equals(method) || "PATCH".equals(method) || "PUT".equals(method) || "DELETE".equals(method)) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.GET();
        }

        if (cookieHeader != null && !cookieHeader.isBlank()) {
            builder.header("Cookie", cookieHeader);
        }
        if (csrfToken != null && !csrfToken.isBlank()) {
            builder.header("X-CSRF-TOKEN", csrfToken);
            builder.header("Origin", "http://localhost:3000");
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String extractSessionCookie(HttpResponse<?> res) {
        return res.headers().allValues("Set-Cookie").stream()
            .filter(c -> c.startsWith("library_session="))
            .map(c -> c.substring("library_session=".length()).split(";", 2)[0])
            .findFirst()
            .orElse("");
    }

    private JsonNode findById(JsonNode arrayNode, String id) {
        for (JsonNode item : arrayNode) {
            if (id.equals(item.path("id").asString())) {
                return item;
            }
        }
        return null;
    }

    private JsonNode json(HttpResponse<String> res) {
        return objectMapper.readTree(res.body());
    }

    private record AuthSession(String cookieHeader, String csrfToken) {
    }
}
