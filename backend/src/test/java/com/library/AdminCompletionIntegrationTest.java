package com.library;

import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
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
 * Integration tests for Slice 09 — Admin Dashboard, Reader Lock/Unlock (BR-14),
 * self/admin lock protection, and Admin Profile/Password revocation.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AdminCompletionIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;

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
    void adminDashboardReaderGovernanceLockUnlockAndAdminPasswordWorkEndToEnd() throws Exception {
        String adminEmail = "adm-s9-" + UUID.randomUUID() + "@example.com";
        User admin = userRepository.save(new User(null, adminEmail, passwordEncoder.encode("StrongPass#2026!"), "Admin S9", UserRole.ADMIN));
        AuthSession adminSession = login(adminEmail, "StrongPass#2026!", true);
        AuthSession adminSession2 = login(adminEmail, "StrongPass#2026!", true);

        String otherAdminEmail = "adm2-s9-" + UUID.randomUUID() + "@example.com";
        User otherAdmin = userRepository.save(new User(null, otherAdminEmail, passwordEncoder.encode("StrongPass#2026!"), "Admin 2", UserRole.ADMIN));

        String readerEmail = "rdr-s9-" + UUID.randomUUID() + "@example.com";
        User reader = userRepository.save(new User(null, readerEmail, passwordEncoder.encode("StrongPass#2026!"), "Độc giả S9", UserRole.READER));
        AuthSession readerSession = login(readerEmail, "StrongPass#2026!", false);

        // 1. Dashboard stats match DB
        HttpResponse<String> dashRes = sendJson("GET", "/api/v1/admin/dashboard", null, adminSession.cookieHeader(), null);
        assertThat(dashRes.statusCode()).isEqualTo(200);
        assertThat(json(dashRes).path("data").path("totalReaders").asLong()).isGreaterThanOrEqualTo(1L);

        // 2. /admin/users returns ONLY readers (never admin accounts)
        HttpResponse<String> listRes = sendJson("GET", "/api/v1/admin/users?q=" + readerEmail, null, adminSession.cookieHeader(), null);
        assertThat(listRes.statusCode()).isEqualTo(200);
        assertThat(json(listRes).path("data").size()).isEqualTo(1);
        assertThat(json(listRes).path("data").get(0).path("email").asString()).isEqualTo(readerEmail);

        HttpResponse<String> searchAdmin = sendJson("GET", "/api/v1/admin/users?q=" + adminEmail, null, adminSession.cookieHeader(), null);
        assertThat(json(searchAdmin).path("data").size()).isZero();

        // 3. Cannot lock self (422) or another Admin (403)
        assertThat(sendJson("PATCH", "/api/v1/admin/users/" + admin.getId() + "/status",
            Map.of("status", "locked"), adminSession.cookieHeader(), adminSession.csrfToken()).statusCode())
            .isEqualTo(422);
        assertThat(sendJson("PATCH", "/api/v1/admin/users/" + otherAdmin.getId() + "/status",
            Map.of("status", "locked"), adminSession.cookieHeader(), adminSession.csrfToken()).statusCode())
            .isEqualTo(403);

        // 4. Lock Reader -> immediate rejection of Reader's active session (BR-14), public browsing still allowed!
        HttpResponse<String> lockRes = sendJson("PATCH", "/api/v1/admin/users/" + reader.getId() + "/status",
            Map.of("status", "locked"), adminSession.cookieHeader(), adminSession.csrfToken());
        assertThat(lockRes.statusCode()).isEqualTo(200);
        assertThat(json(lockRes).path("data").path("status").asString()).isEqualTo("locked");

        // Reader's existing session rejected immediately on protected endpoint (401/403)
        int lockedProtectedStatus = sendJson("GET", "/api/v1/account/profile", null, readerSession.cookieHeader(), null).statusCode();
        assertThat(lockedProtectedStatus).isIn(401, 403);
        // Reader still reads public catalog (BR-14)
        assertThat(sendJson("GET", "/api/v1/books", null, readerSession.cookieHeader(), null).statusCode()).isEqualTo(200);

        // Unlock Reader -> fresh login works cleanly (old session stays dead per UF-19)
        HttpResponse<String> unlockRes = sendJson("PATCH", "/api/v1/admin/users/" + reader.getId() + "/status",
            Map.of("status", "active"), adminSession.cookieHeader(), adminSession.csrfToken());
        assertThat(unlockRes.statusCode()).isEqualTo(200);
        assertThat(sendJson("GET", "/api/v1/account/profile", null, readerSession.cookieHeader(), null).statusCode()).isEqualTo(401);
        AuthSession readerFresh = login(readerEmail, "StrongPass#2026!", false);
        assertThat(sendJson("GET", "/api/v1/account/profile", null, readerFresh.cookieHeader(), null).statusCode()).isEqualTo(200);

        // 5. Admin profile update & password change revoking adminSession2 (BR-14)
        HttpResponse<String> admProf = sendJson("PATCH", "/api/v1/admin/profile",
            Map.of("displayName", "Quản trị viên Chính"), adminSession.cookieHeader(), adminSession.csrfToken());
        assertThat(admProf.statusCode()).isEqualTo(200);
        assertThat(json(admProf).path("data").path("displayName").asString()).isEqualTo("Quản trị viên Chính");

        HttpResponse<String> admPw = sendJson("POST", "/api/v1/admin/password",
            Map.of("currentPassword", "StrongPass#2026!", "newPassword", "AdminNew#2026!"),
            adminSession.cookieHeader(), adminSession.csrfToken());
        assertThat(admPw.statusCode()).isEqualTo(204);
        assertThat(sendJson("GET", "/api/v1/admin/dashboard", null, adminSession2.cookieHeader(), null).statusCode()).isEqualTo(401);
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
