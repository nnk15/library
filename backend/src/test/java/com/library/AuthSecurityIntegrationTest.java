package com.library;

import com.library.security.ClientIpResolver;
import com.library.security.DatabaseRateLimiter;
import com.library.security.SessionRevocationService;
import com.library.security.SessionValidationFilter;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import com.library.user.UserStatus;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full end-to-end integration tests for Slice 02 Auth, RBAC, Spring Session JDBC,
 * CSRF, Origin/Referer validation, auth_revision revocation, absolute 7-day timeout,
 * Rate Limiting (including rollback safety & concurrent bursts), and HMAC-signed proxy Client IP
 * running against a real embedded Tomcat + Testcontainers PostgreSQL 16.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthSecurityIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private SessionRevocationService sessionRevocationService;

    @Autowired
    private ClientIpResolver clientIpResolver;

    @Autowired
    private DatabaseRateLimiter databaseRateLimiter;

    @Autowired
    private FindByIndexNameSessionRepository<? extends Session> sessionRepository;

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
    void csrfOriginAndRefererChecksProtectUnsafeRequests() throws Exception {
        // 1. POST without CSRF token -> 403 CSRF_INVALID
        HttpResponse<String> noCsrf = sendPost("/api/v1/auth/login",
            Map.of("email", "nobody@example.com", "password", "StrongPass!99"),
            null, null, "http://localhost:3000", null, null, null);
        assertThat(noCsrf.statusCode()).isEqualTo(403);
        assertThat(json(noCsrf).path("error").path("code").asString()).isEqualTo("CSRF_INVALID");

        // 2. Fetch CSRF token + session cookie
        CsrfSession csrf = fetchCsrf(null);
        assertThat(csrf.token()).isNotBlank();
        assertThat(csrf.cookieValue()).isNotBlank();
        assertThat(csrf.rawSetCookie()).contains("library_session=");
        assertThat(csrf.rawSetCookie()).containsIgnoringCase("HttpOnly");
        assertThat(csrf.rawSetCookie()).containsIgnoringCase("SameSite=Lax");

        // 3. POST with valid CSRF but evil Origin -> 403 CSRF_INVALID
        HttpResponse<String> evilOrigin = sendPost("/api/v1/auth/login",
            Map.of("email", "nobody@example.com", "password", "StrongPass!99"),
            csrf.cookieHeader(), csrf.token(), "https://evil.example.com", null, null, null);
        assertThat(evilOrigin.statusCode()).isEqualTo(403);
        assertThat(json(evilOrigin).path("error").path("code").asString()).isEqualTo("CSRF_INVALID");

        // 4. POST without Origin but evil Referer -> 403 CSRF_INVALID
        HttpResponse<String> evilReferer = sendPost("/api/v1/auth/login",
            Map.of("email", "nobody@example.com", "password", "StrongPass!99"),
            csrf.cookieHeader(), csrf.token(), null, "https://evil.example.com/phish", null, null);
        assertThat(evilReferer.statusCode()).isEqualTo(403);
        assertThat(json(evilReferer).path("error").path("code").asString()).isEqualTo("CSRF_INVALID");

        // 5. POST without Origin but valid Referer -> passes OriginCheckFilter into AuthService (401)
        HttpResponse<String> validReferer = sendPost("/api/v1/auth/login",
            Map.of("email", "nobody@example.com", "password", "StrongPass!99"),
            csrf.cookieHeader(), csrf.token(), null, "http://localhost:3000/login", null, null);
        assertThat(validReferer.statusCode()).isEqualTo(401);
        assertThat(json(validReferer).path("error").path("code").asString()).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void registerValidatesPasswordPolicyDuplicateEmailAndCountsFailuresInRateLimit() throws Exception {
        CsrfSession csrf = fetchCsrf(null);
        String uniqueEmail = "reader-" + UUID.randomUUID() + "@example.com";
        String clientIpA = "203.0.113.10";
        String sigA = clientIpResolver.signForTesting(clientIpA);

        // Attempt 1: Weak password (common blocklist) -> 422 VALIDATION_ERROR (must STILL count toward register_ip)
        HttpResponse<String> weakRes = sendPost("/api/v1/auth/register",
            Map.of("displayName", "Độc giả A", "email", uniqueEmail, "password", "12345678"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, clientIpA, sigA);
        assertThat(weakRes.statusCode()).isEqualTo(422);
        assertThat(json(weakRes).path("error").path("code").asString()).isEqualTo("VALIDATION_ERROR");
        assertThat(json(weakRes).path("error").path("fields").has("password")).isTrue();

        // Attempt 2: Short password (< 8 chars) -> 422 (must STILL count if Bean Validation fails? No, Bean Validation runs before service;
        // use 8-char weak password "password" so it hits AuthService validation & throws ApiException 422)
        HttpResponse<String> weakRes2 = sendPost("/api/v1/auth/register",
            Map.of("displayName", "Độc giả A", "email", uniqueEmail, "password", "password"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, clientIpA, sigA);
        assertThat(weakRes2.statusCode()).isEqualTo(422);

        // Attempt 3: Valid registration -> 201 with role=reader
        HttpResponse<String> okRes = sendPost("/api/v1/auth/register",
            Map.of("displayName", "  Nguyễn Văn A  ", "email", uniqueEmail.toUpperCase(), "password", "VanHocVietNam!2026"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, clientIpA, sigA);
        assertThat(okRes.statusCode()).isEqualTo(201);
        JsonNode created = json(okRes).path("data");
        assertThat(created.path("email").asString()).isEqualTo(uniqueEmail.toLowerCase());
        assertThat(created.path("displayName").asString()).isEqualTo("Nguyễn Văn A");
        assertThat(created.path("role").asString()).isEqualTo("reader");
        assertThat(created.path("status").asString()).isEqualTo("active");

        // Attempts 4 & 5: Duplicate email (case-insensitive) -> 409 REGISTRATION_CONFLICT (must STILL count, never rollback)
        for (int i = 4; i <= 5; i++) {
            HttpResponse<String> dupRes = sendPost("/api/v1/auth/register",
                Map.of("displayName", "Another", "email", uniqueEmail, "password", "AnotherStrong!2026"),
                csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, clientIpA, sigA);
            assertThat(dupRes.statusCode()).isEqualTo(409);
            assertThat(json(dupRes).path("error").path("code").asString()).isEqualTo("REGISTRATION_CONFLICT");
        }

        // Attempt 6 from same signed IP A -> 429 RATE_LIMIT_EXCEEDED even with fresh valid email!
        HttpResponse<String> rateLimitedA = sendPost("/api/v1/auth/register",
            Map.of("displayName", "Blocked User", "email", "fresh-" + UUID.randomUUID() + "@example.com", "password", "FreshStrong!2026"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, clientIpA, sigA);
        assertThat(rateLimitedA.statusCode()).isEqualTo(429);
        assertThat(json(rateLimitedA).path("error").path("code").asString()).isEqualTo("RATE_LIMIT_EXCEEDED");
        assertThat(rateLimitedA.headers().firstValue("Retry-After")).isPresent();

        // Different user behind proxy (signed IP B) must NOT share IP A's rate-limit bucket -> 201 Created
        String clientIpB = "203.0.113.20";
        String sigB = clientIpResolver.signForTesting(clientIpB);
        HttpResponse<String> okUserB = sendPost("/api/v1/auth/register",
            Map.of("displayName", "Độc giả B", "email", "user-b-" + UUID.randomUUID() + "@example.com", "password", "VanHocVietNam!2026"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, clientIpB, sigB);
        assertThat(okUserB.statusCode()).isEqualTo(201);
    }

    @Test
    void spoofedProxyClientIpHeaderCannotBypassRateLimit() throws Exception {
        CsrfSession csrf = fetchCsrf(null);

        // Attacker rotates X-Library-Client-IP on every request with an invalid signature ->
        // Backend ignores spoofed header and counts all 5 attempts under remoteAddr (127.0.0.1)
        for (int i = 1; i <= 5; i++) {
            HttpResponse<String> res = sendPost("/api/v1/auth/register",
                Map.of("displayName", "Spoof", "email", "spoof-" + i + "@example.com", "password", "12345678"),
                csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null,
                "198.51.100." + i, "0000deadbeefinvalid");
            assertThat(res.statusCode()).isEqualTo(422);
        }

        HttpResponse<String> sixth = sendPost("/api/v1/auth/register",
            Map.of("displayName", "Spoof", "email", "spoof-6@example.com", "password", "ValidStrong!2026"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null,
            "198.51.100.99", "0000deadbeefinvalid");
        assertThat(sixth.statusCode()).isEqualTo(429);
        assertThat(json(sixth).path("error").path("code").asString()).isEqualTo("RATE_LIMIT_EXCEEDED");
    }

    @Test
    void loginRotatesSessionAndCsrfEnforcesRbacAndLogoutInvalidatesSession() throws Exception {
        String readerEmail = "rbac-reader-" + UUID.randomUUID() + "@example.com";
        String adminEmail = "rbac-admin-" + UUID.randomUUID() + "@example.com";
        User reader = createUser(readerEmail, "ReaderStrong!2026", "Độc giả Test", UserRole.READER, UserStatus.ACTIVE);
        User admin = createUser(adminEmail, "AdminStrong!2026", "Quản trị Test", UserRole.ADMIN, UserStatus.ACTIVE);

        // Guest accessing protected routes -> 401 UNAUTHENTICATED
        assertThat(sendGet("/api/v1/auth/me", null).statusCode()).isEqualTo(401);
        assertThat(sendGet("/api/v1/account/profile", null).statusCode()).isEqualTo(401);
        assertThat(sendGet("/api/v1/admin/profile", null).statusCode()).isEqualTo(401);

        // Reader cannot log in through /auth/admin/login -> 403 FORBIDDEN without creating authenticated session
        CsrfSession preAdminTry = fetchCsrf(null);
        HttpResponse<String> readerAtAdminPortal = sendPost("/api/v1/auth/admin/login",
            Map.of("email", readerEmail, "password", "ReaderStrong!2026"),
            preAdminTry.cookieHeader(), preAdminTry.token(), "http://localhost:3000", null, null, null);
        assertThat(readerAtAdminPortal.statusCode()).isEqualTo(403);
        assertThat(json(readerAtAdminPortal).path("error").path("code").asString()).isEqualTo("FORBIDDEN");
        assertThat(sendGet("/api/v1/auth/me", preAdminTry.cookieHeader()).statusCode()).isEqualTo(401);

        // Reader logs in via /auth/login -> session ID rotates + stored in SPRING_SESSION with PRINCIPAL_NAME = userId
        CsrfSession preLogin = fetchCsrf(null);
        HttpResponse<String> loginRes = sendPost("/api/v1/auth/login",
            Map.of("email", readerEmail, "password", "ReaderStrong!2026"),
            preLogin.cookieHeader(), preLogin.token(), "http://localhost:3000", null, null, null);
        assertThat(loginRes.statusCode()).isEqualTo(200);
        assertThat(loginRes.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        String rotatedCookie = extractSessionCookie(loginRes);
        assertThat(rotatedCookie).isNotBlank().isNotEqualTo(preLogin.cookieValue());

        // Verify SPRING_SESSION has PRINCIPAL_NAME = reader UUID
        Integer sessionCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?",
            Integer.class,
            reader.getId().toString()
        );
        assertThat(sessionCount).isGreaterThanOrEqualTo(1);

        // Old CSRF token must be rejected after login rotation
        String readerCookieHeader = "library_session=" + rotatedCookie;
        HttpResponse<String> staleCsrfLogout = sendPost("/api/v1/auth/logout",
            Map.of(), readerCookieHeader, preLogin.token(), "http://localhost:3000", null, null, null);
        assertThat(staleCsrfLogout.statusCode()).isEqualTo(403);
        assertThat(json(staleCsrfLogout).path("error").path("code").asString()).isEqualTo("CSRF_INVALID");

        // Reader can access /auth/me & /account/profile (200), blocked from /admin/profile (403)
        HttpResponse<String> meRes = sendGet("/api/v1/auth/me", readerCookieHeader);
        assertThat(meRes.statusCode()).isEqualTo(200);
        assertThat(json(meRes).path("data").path("id").asString()).isEqualTo(reader.getId().toString());
        assertThat(sendGet("/api/v1/account/profile", readerCookieHeader).statusCode()).isEqualTo(200);
        assertThat(sendGet("/api/v1/admin/profile", readerCookieHeader).statusCode()).isEqualTo(403);

        // Fetch fresh CSRF token and logout -> 204; old cookie becomes 401
        CsrfSession postLoginCsrf = fetchCsrf(readerCookieHeader);
        HttpResponse<String> logoutRes = sendPost("/api/v1/auth/logout",
            Map.of(), readerCookieHeader, postLoginCsrf.token(), "http://localhost:3000", null, null, null);
        assertThat(logoutRes.statusCode()).isEqualTo(204);
        assertThat(sendGet("/api/v1/auth/me", readerCookieHeader).statusCode()).isEqualTo(401);

        // Admin logs in via /auth/admin/login -> can access /admin/profile (200), blocked from /account/profile (403)
        CsrfSession adminPre = fetchCsrf(null);
        HttpResponse<String> adminLogin = sendPost("/api/v1/auth/admin/login",
            Map.of("email", adminEmail, "password", "AdminStrong!2026"),
            adminPre.cookieHeader(), adminPre.token(), "http://localhost:3000", null, null, null);
        assertThat(adminLogin.statusCode()).isEqualTo(200);
        assertThat(json(adminLogin).path("data").path("role").asString()).isEqualTo("admin");
        String adminCookieHeader = "library_session=" + extractSessionCookie(adminLogin);
        assertThat(sendGet("/api/v1/admin/profile", adminCookieHeader).statusCode()).isEqualTo(200);
        assertThat(sendGet("/api/v1/account/profile", adminCookieHeader).statusCode()).isEqualTo(403);
        assertThat(json(sendGet("/api/v1/auth/me", adminCookieHeader)).path("data").path("id").asString())
            .isEqualTo(admin.getId().toString());
    }

    @Test
    void lockedAccountPreventsEnumerationAndImmediateSessionRevocationWorks() throws Exception {
        // 1. Pre-locked account: wrong password -> 401 INVALID_CREDENTIALS; right password -> 403 ACCOUNT_LOCKED
        String lockedEmail = "locked-" + UUID.randomUUID() + "@example.com";
        createUser(lockedEmail, "LockedRight!2026", "Locked User", UserRole.READER, UserStatus.LOCKED);

        CsrfSession csrf = fetchCsrf(null);
        HttpResponse<String> wrongPw = sendPost("/api/v1/auth/login",
            Map.of("email", lockedEmail, "password", "CompletelyWrong!99"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, null, null);
        assertThat(wrongPw.statusCode()).isEqualTo(401);
        assertThat(json(wrongPw).path("error").path("code").asString()).isEqualTo("INVALID_CREDENTIALS");

        HttpResponse<String> rightPw = sendPost("/api/v1/auth/login",
            Map.of("email", lockedEmail, "password", "LockedRight!2026"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, null, null);
        assertThat(rightPw.statusCode()).isEqualTo(403);
        assertThat(json(rightPw).path("error").path("code").asString()).isEqualTo("ACCOUNT_LOCKED");

        // 2. Active user logs in, then account is locked in DB ->
        //    public endpoint still works (BR-14), protected endpoint returns 403 ACCOUNT_LOCKED
        String liveEmail = "live-lock-" + UUID.randomUUID() + "@example.com";
        User liveUser = createUser(liveEmail, "LiveStrong!2026", "Live User", UserRole.READER, UserStatus.ACTIVE);
        String liveCookie = loginAndGetCookie(liveEmail, "LiveStrong!2026");
        assertThat(sendGet("/api/v1/auth/me", liveCookie).statusCode()).isEqualTo(200);

        liveUser.setStatus(UserStatus.LOCKED);
        userRepository.saveAndFlush(liveUser);
        assertThat(sendGet("/api/v1/system/ping", liveCookie).statusCode()).isEqualTo(200);

        String liveEmail2 = "live-lock2-" + UUID.randomUUID() + "@example.com";
        User liveUser2 = createUser(liveEmail2, "LiveStrong!2026", "Live User 2", UserRole.READER, UserStatus.ACTIVE);
        String liveCookie2 = loginAndGetCookie(liveEmail2, "LiveStrong!2026");
        liveUser2.setStatus(UserStatus.LOCKED);
        userRepository.saveAndFlush(liveUser2);
        HttpResponse<String> lockedMe = sendGet("/api/v1/auth/me", liveCookie2);
        assertThat(lockedMe.statusCode()).isEqualTo(403);
        assertThat(json(lockedMe).path("error").path("code").asString()).isEqualTo("ACCOUNT_LOCKED");

        // 3. auth_revision bump via SessionRevocationService immediately deletes SPRING_SESSION & rejects old cookie
        String revEmail = "rev-" + UUID.randomUUID() + "@example.com";
        User revUser = createUser(revEmail, "RevStrong!2026", "Rev User", UserRole.READER, UserStatus.ACTIVE);
        String revCookie = loginAndGetCookie(revEmail, "RevStrong!2026");
        assertThat(sendGet("/api/v1/auth/me", revCookie).statusCode()).isEqualTo(200);

        sessionRevocationService.incrementRevisionAndRevokeAll(revUser.getId());

        Integer remainingSessions = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?",
            Integer.class,
            revUser.getId().toString()
        );
        assertThat(remainingSessions).isZero();
        assertThat(sendGet("/api/v1/auth/me", revCookie).statusCode()).isEqualTo(401);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void absoluteSevenDayTimeoutRejectsExpiredSession() throws Exception {
        String email = "timeout-" + UUID.randomUUID() + "@example.com";
        User user = createUser(email, "TimeoutStrong!2026", "Timeout User", UserRole.READER, UserStatus.ACTIVE);
        String cookie = loginAndGetCookie(email, "TimeoutStrong!2026");
        assertThat(sendGet("/api/v1/auth/me", cookie).statusCode()).isEqualTo(200);

        Map<String, ? extends Session> sessions = sessionRepository.findByPrincipalName(user.getId().toString());
        assertThat(sessions).isNotEmpty();
        FindByIndexNameSessionRepository rawRepo = sessionRepository;
        for (Session s : sessions.values()) {
            s.setAttribute(SessionValidationFilter.ATTR_AUTH_CREATED_AT,
                Instant.now().minus(Duration.ofDays(8)).toEpochMilli());
            rawRepo.save(s);
        }

        HttpResponse<String> expiredRes = sendGet("/api/v1/auth/me", cookie);
        assertThat(expiredRes.statusCode()).isEqualTo(401);
        assertThat(json(expiredRes).path("error").path("code").asString()).isEqualTo("SESSION_EXPIRED");
    }

    @Test
    void loginRateLimitBlocksAfterFiveFailedAttemptsWithRetryAfterAndHashedKeys() throws Exception {
        String email = "ratelimit-" + UUID.randomUUID() + "@example.com";
        createUser(email, "CorrectPass!2026", "Rate User", UserRole.READER, UserStatus.ACTIVE);

        CsrfSession csrf = fetchCsrf(null);
        for (int i = 1; i <= 5; i++) {
            HttpResponse<String> fail = sendPost("/api/v1/auth/login",
                Map.of("email", email, "password", "WrongPass!" + i),
                csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, null, null);
            assertThat(fail.statusCode()).as("Attempt %d should return 401", i).isEqualTo(401);
        }

        // 6th attempt -> 429 RATE_LIMIT_EXCEEDED + Retry-After header
        HttpResponse<String> blocked = sendPost("/api/v1/auth/login",
            Map.of("email", email, "password", "CorrectPass!2026"),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, null, null);
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(json(blocked).path("error").path("code").asString()).isEqualTo("RATE_LIMIT_EXCEEDED");
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();

        // Verify raw email is NEVER stored in plaintext inside rate_limits.key
        List<String> keys = jdbcTemplate.queryForList("SELECT key FROM rate_limits", String.class);
        assertThat(keys).isNotEmpty();
        assertThat(keys).noneMatch(k -> k.contains(email));
    }

    @Test
    void concurrentLoginBurstAtomicallyAllowsOnlyFiveAttemptsBefore429() throws Exception {
        String email = "burst-" + UUID.randomUUID() + "@example.com";
        createUser(email, "BurstCorrect!2026", "Burst User", UserRole.READER, UserStatus.ACTIVE);
        CsrfSession csrf = fetchCsrf(null);

        int totalThreads = 10;
        CountDownLatch readyLatch = new CountDownLatch(totalThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);

        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < totalThreads; i++) {
                final int idx = i;
                Callable<Integer> task = () -> {
                    readyLatch.countDown();
                    startLatch.await();
                    HttpResponse<String> res = sendPost("/api/v1/auth/login",
                        Map.of("email", email, "password", "BurstWrong!" + idx),
                        csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, null, null);
                    return res.statusCode();
                };
                futures.add(pool.submit(task));
            }

            readyLatch.await();
            startLatch.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }

            long unauthorizedCount = statuses.stream().filter(s -> s == 401).count();
            long rateLimitedCount = statuses.stream().filter(s -> s == 429).count();

            assertThat(unauthorizedCount).isEqualTo(5);
            assertThat(rateLimitedCount).isEqualTo(5);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void purgeExpiredBucketsRemovesOnlyExpiredRateLimitRows() {
        jdbcTemplate.update(
            "INSERT INTO rate_limits (key, request_count, reset_at) VALUES (?, 3, NOW() - INTERVAL '10 minutes')",
            "expired_test_key"
        );
        jdbcTemplate.update(
            "INSERT INTO rate_limits (key, request_count, reset_at) VALUES (?, 2, NOW() + INTERVAL '10 minutes')",
            "active_test_key"
        );

        int purged = databaseRateLimiter.purgeExpiredBuckets();
        assertThat(purged).isGreaterThanOrEqualTo(1);

        List<String> remaining = jdbcTemplate.queryForList("SELECT key FROM rate_limits", String.class);
        assertThat(remaining).contains("active_test_key");
        assertThat(remaining).doesNotContain("expired_test_key");
    }

    private User createUser(String email, String rawPassword, String displayName, UserRole role, UserStatus status) {
        User user = new User(null, email, passwordEncoder.encode(rawPassword), displayName, role);
        user.setStatus(status);
        return userRepository.saveAndFlush(user);
    }

    private String loginAndGetCookie(String email, String password) throws Exception {
        CsrfSession csrf = fetchCsrf(null);
        HttpResponse<String> res = sendPost("/api/v1/auth/login",
            Map.of("email", email, "password", password),
            csrf.cookieHeader(), csrf.token(), "http://localhost:3000", null, null, null);
        assertThat(res.statusCode()).isEqualTo(200);
        return "library_session=" + extractSessionCookie(res);
    }

    private CsrfSession fetchCsrf(String existingCookieHeader) throws Exception {
        HttpResponse<String> res = sendGet("/api/v1/auth/csrf", existingCookieHeader);
        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        String token = json(res).path("data").path("token").asString();
        String rawSetCookie = res.headers().allValues("Set-Cookie").stream()
            .filter(c -> c.startsWith("library_session="))
            .findFirst()
            .orElse("");
        String cookieVal = extractSessionCookie(res);
        String header = !cookieVal.isBlank() ? "library_session=" + cookieVal : existingCookieHeader;
        return new CsrfSession(token, cookieVal, header, rawSetCookie);
    }

    private HttpResponse<String> sendGet(String path, String cookieHeader) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + path))
            .GET();
        if (cookieHeader != null && !cookieHeader.isBlank()) {
            builder.header("Cookie", cookieHeader);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sendPost(
        String path,
        Object body,
        String cookieHeader,
        String csrfToken,
        String origin,
        String referer,
        String clientIp,
        String proxyAuthSig
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        if (cookieHeader != null && !cookieHeader.isBlank()) {
            builder.header("Cookie", cookieHeader);
        }
        if (csrfToken != null && !csrfToken.isBlank()) {
            builder.header("X-CSRF-TOKEN", csrfToken);
        }
        if (origin != null && !origin.isBlank()) {
            builder.header("Origin", origin);
        }
        if (referer != null && !referer.isBlank()) {
            builder.header("Referer", referer);
        }
        if (clientIp != null && !clientIp.isBlank()) {
            builder.header(ClientIpResolver.HEADER_CLIENT_IP, clientIp);
        }
        if (proxyAuthSig != null && !proxyAuthSig.isBlank()) {
            builder.header(ClientIpResolver.HEADER_PROXY_AUTH, proxyAuthSig);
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

    private JsonNode json(HttpResponse<String> res) {
        return objectMapper.readTree(res.body());
    }

    private record CsrfSession(String token, String cookieValue, String cookieHeader, String rawSetCookie) {
    }
}
