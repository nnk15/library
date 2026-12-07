package com.library;

import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.junit.jupiter.api.AfterAll;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "app.auth.email.enabled=true",
    "spring.mail.host=localhost",
    "spring.mail.properties.mail.smtp.auth=false",
    "spring.mail.properties.mail.smtp.starttls.enable=false",
    "spring.mail.properties.mail.smtp.starttls.required=false"
})
class AccountRecoveryIntegrationTest {

    private static final String PASSWORD = "LibraryStrong!2026";
    private static final String NEW_PASSWORD = "NewLibraryStrong!2026";
    private static final String OLD_PASSWORD = "OldLibraryStrong!2026";
    private static final String ORIGIN = "http://localhost:3000";
    private static final String GOOGLE_CLIENT = "library-test-client";
    private static final MockGoogle GOOGLE = new MockGoogle();
    private static final MockSmtp SMTP = new MockSmtp();

    @LocalServerPort int port;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    private final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void setupGoogle(DynamicPropertyRegistry registry) {
        registry.add("app.auth.google.client-id", () -> GOOGLE_CLIENT);
        registry.add("app.auth.google.client-secret", () -> "test-client-secret");
        registry.add("app.auth.google.token-uri", () -> GOOGLE.url("/token"));
        registry.add("app.auth.google.jwk-uri", () -> GOOGLE.url("/keys"));
        registry.add("spring.mail.port", () -> SMTP.server.getLocalPort());
    }

    @AfterAll
    static void stopMocks() throws IOException {
        GOOGLE.server.stop(0);
        SMTP.server.close();
    }

    @BeforeEach
    void clearRateLimits() {
        jdbc.update("DELETE FROM rate_limits");
    }

    @Test
    void passwordRegistrationRequiresVerificationAndExistingAccountKeepsAccess() throws Exception {
        String legacyEmail = email();
        User legacy = users.saveAndFlush(new User(null, legacyEmail, encoder.encode(PASSWORD), "Legacy Reader", UserRole.READER));
        var legacyLogin = login(legacyEmail, PASSWORD, csrf(null));
        assertThat(legacyLogin.statusCode()).isEqualTo(200);
        assertThat(body(legacyLogin).path("data").path("emailVerified").asBoolean(true)).isFalse();
        assertThat(body(legacyLogin).path("data").path("id").asString()).isEqualTo(legacy.getId().toString());

        String email = email();
        Session session = csrf(null);
        var registration = post("register", Map.of("email", email, "displayName", "New Reader", "password", PASSWORD), session);
        assertThat(registration.statusCode()).isEqualTo(202);
        assertThat(body(registration).path("data").path("emailVerificationRequired").asBoolean()).isTrue();
        var duplicate = post("register", Map.of("email", email, "displayName", "Duplicate", "password", OLD_PASSWORD), session);
        assertThat(duplicate.statusCode()).isEqualTo(202);
        assertThat(body(duplicate)).isEqualTo(body(registration));
        assertThat(login(email, OLD_PASSWORD, session).statusCode()).isEqualTo(401);
        var blocked = login(email, PASSWORD, session);
        assertThat(blocked.statusCode()).isEqualTo(403);
        assertThat(body(blocked).path("error").path("code").asString()).isEqualTo("EMAIL_VERIFICATION_REQUIRED");
    }

    @Test
    void recoveryRespondsTheSameForExistingAndUnknownAccounts() throws Exception {
        String email = email();
        users.saveAndFlush(new User(null, email, encoder.encode(PASSWORD), "Existing Reader", UserRole.READER));
        Session session = csrf(null);
        for (String route : new String[]{"forgot-password", "resend-verification"}) {
            var existing = post(route, Map.of("email", email), session);
            var missing = post(route, Map.of("email", email()), session);
            assertThat(existing.statusCode()).isEqualTo(202);
            assertThat(missing.statusCode()).isEqualTo(202);
            assertThat(existing.body()).isEqualTo(missing.body());
        }
    }

    @Test
    void verificationAndResetTokensExpireArePurposeBoundAndCannotBeReused() throws Exception {
        String email = email();
        Session guest = csrf(null);
        var registration = post("register", Map.of("email", email, "displayName", "New Reader", "password", OLD_PASSWORD), guest);
        assertThat(registration.statusCode()).isEqualTo(202);
        var userId = users.findByEmail(email).orElseThrow().getId();
        String expired = SMTP.readToken(email, "/verify-email");
        assertThat(jdbc.queryForObject("SELECT token_hash FROM auth_email_tokens WHERE user_id = ?", String.class, userId))
            .isNotEqualTo(expired).hasSize(64);

        jdbc.update("UPDATE auth_email_tokens SET expires_at = now() - INTERVAL '1 minute' WHERE user_id = ?", userId);
        assertThat(post("verify-email", Map.of("token", expired), guest).statusCode()).isEqualTo(422);

        assertThat(post("resend-verification", Map.of("email", email), guest).statusCode()).isEqualTo(202);
        String verification = SMTP.readToken(email, "/verify-email");
        assertThat(post("reset-password", Map.of("token", verification, "password", NEW_PASSWORD), guest).statusCode()).isEqualTo(422);
        assertThat(post("verify-email", Map.of("token", verification), guest).statusCode()).isEqualTo(204);
        assertThat(post("verify-email", Map.of("token", verification), guest).statusCode()).isEqualTo(422);

        var login = login(email, OLD_PASSWORD, guest);
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(body(login).path("data").path("emailVerified").asBoolean()).isTrue();
        String loggedIn = sessionCookie(login);

        assertThat(post("forgot-password", Map.of("email", email), csrf(null)).statusCode()).isEqualTo(202);
        String reset = SMTP.readToken(email, "/reset-password");
        assertThat(post("reset-password", Map.of("token", reset, "password", NEW_PASSWORD), csrf(null)).statusCode()).isEqualTo(204);
        assertThat(post("reset-password", Map.of("token", reset, "password", NEW_PASSWORD), csrf(null)).statusCode()).isEqualTo(422);
        assertThat(get("me", loggedIn).statusCode()).isEqualTo(401);
        assertThat(login(email, OLD_PASSWORD, csrf(null)).statusCode()).isEqualTo(401);
        assertThat(login(email, NEW_PASSWORD, csrf(null)).statusCode()).isEqualTo(200);
    }

    @Test
    void resetLinkBecomesInvalidAfterAnIndependentCredentialChange() throws Exception {
        String email = email();
        User user = users.saveAndFlush(new User(null, email, encoder.encode(OLD_PASSWORD), "Reader", UserRole.READER));
        String reset = token();
        setToken(user.getId(), "reset_password", reset, 20);
        jdbc.update("UPDATE users SET auth_revision = auth_revision + 1 WHERE id = ?", user.getId());
        assertThat(post("reset-password", Map.of("token", reset, "password", NEW_PASSWORD), csrf(null)).statusCode()).isEqualTo(422);
        assertThat(login(email, OLD_PASSWORD, csrf(null)).statusCode()).isEqualTo(200);
    }

    @Test
    void googleFlowBindsAndConsumesBrowserStateAndValidatesTheSignedIdentity() throws Exception {
        Session guest = csrf(null);
        Link start = startGoogle(guest, "//evil.example/", false);
        String email = UUID.randomUUID() + "@gmail.com";
        GOOGLE.response.set(signedIdentity("sub-replay", email, start.nonce(), GOOGLE_CLIENT));
        int exchanges = GOOGLE.exchanges.get();
        assertThat(location(callback(start, csrf(null)))).isEqualTo("/login?google=error");
        assertThat(GOOGLE.exchanges.get()).isEqualTo(exchanges);

        var loggedIn = callback(start, guest);
        assertThat(location(loggedIn)).isEqualTo("/");
        assertThat(GOOGLE.exchanges.get()).isEqualTo(exchanges + 1);
        assertThat(sessionCookie(loggedIn)).isNotEqualTo(guest.cookie());
        var me = body(get("me", sessionCookie(loggedIn))).path("data");
        assertThat(me.path("email").asString()).isEqualTo(email);
        assertThat(me.path("emailVerified").asBoolean()).isTrue();
        assertThat(location(callback(start, guest))).isEqualTo("/login?google=error");
        assertThat(GOOGLE.exchanges.get()).isEqualTo(exchanges + 1);

        Session otherGuest = csrf(null);
        String wrongAudienceEmail = UUID.randomUUID() + "@gmail.com";
        var wrongAudience = startGoogle(otherGuest, "/books", false);
        GOOGLE.response.set(signedIdentity("sub-audience", wrongAudienceEmail, wrongAudience.nonce(), "another-client"));
        assertThat(location(callback(wrongAudience, otherGuest))).isEqualTo("/login?google=error");
        assertThat(users.existsByEmail(wrongAudienceEmail)).isFalse();

        String wrongNonceEmail = UUID.randomUUID() + "@gmail.com";
        var wrongNonce = startGoogle(otherGuest, "/books", false);
        GOOGLE.response.set(signedIdentity("sub-nonce", wrongNonceEmail, "another-nonce", GOOGLE_CLIENT));
        assertThat(location(callback(wrongNonce, otherGuest))).isEqualTo("/login?google=error");
        assertThat(users.existsByEmail(wrongNonceEmail)).isFalse();
        assertThat(GOOGLE.exchanges.get()).isEqualTo(exchanges + 3);
    }

    @Test
    void googleCannotClaimAnExistingEmailAndExplicitLinkKeepsTheReaderId() throws Exception {
        String email = UUID.randomUUID() + "@gmail.com";
        User reader = users.saveAndFlush(new User(null, email, encoder.encode(PASSWORD), "Legacy Reader", UserRole.READER));
        String subject = "sub-" + UUID.randomUUID();
        var guest = csrf(null);
        Link conflict = startGoogle(guest, "/books", false);
        GOOGLE.response.set(signedIdentity(subject, email, conflict.nonce(), GOOGLE_CLIENT));
        assertThat(location(callback(conflict, guest))).isEqualTo("/login?google=error");
        assertThat(get("me", guest.cookie()).statusCode()).isEqualTo(401);

        var session = csrf(sessionCookie(login(email, PASSWORD, guest)));
        Link link = startGoogle(session, "//evil.example/", true);
        GOOGLE.response.set(signedIdentity(subject, email, link.nonce(), GOOGLE_CLIENT));
        assertThat(location(callback(link, session))).isEqualTo("/account/profile?google=linked");
        var newGuest = csrf(null);
        Link signIn = startGoogle(newGuest, "/books/example", false);
        GOOGLE.response.set(signedIdentity(subject, "changed@gmail.com", signIn.nonce(), GOOGLE_CLIENT));
        var loggedIn = callback(signIn, newGuest);
        assertThat(location(loggedIn)).isEqualTo("/books/example");
        var me = body(get("me", sessionCookie(loggedIn))).path("data");
        assertThat(me.path("id").asString()).isEqualTo(reader.getId().toString());
        assertThat(me.path("email").asString()).isEqualTo(email);
    }

    private Link startGoogle(Session session, String next, boolean link) throws Exception {
        var response = post("google/start", Map.of("next", next, "mode", link ? "link" : "login"), session);
        assertThat(response.statusCode()).isEqualTo(200);
        URI uri = URI.create(body(response).path("data").path("authorizationUrl").asString());
        assertThat(uri.getHost()).isEqualTo("accounts.google.com");
        var params = query(uri.getRawQuery());
        assertThat(params).containsEntry("code_challenge_method", "S256").containsKeys("state", "nonce", "code_challenge");
        return new Link(params.get("state"), params.get("nonce"), params.get("code_challenge"));
    }

    private HttpResponse<String> callback(Link link, Session session) throws Exception {
        GOOGLE.challenge.set(link.challenge());
        return get("google/callback?code=test-code&state=" + link.state(), session.cookie());
    }

    private static String location(HttpResponse<?> response) {
        assertThat(response.statusCode()).isEqualTo(303);
        return response.headers().firstValue("Location").orElseThrow();
    }

    private String signedIdentity(String subject, String email, String nonce, String audience) throws Exception {
        String header = encode(json.writeValueAsBytes(Map.of("alg", "RS256", "kid", "mock-key")));
        String claims = encode(json.writeValueAsBytes(Map.of(
            "iss", "https://accounts.google.com", "aud", audience, "sub", subject, "email", email,
            "email_verified", true, "name", "Google Reader", "nonce", nonce,
            "iat", Instant.now().getEpochSecond(), "exp", Instant.now().plusSeconds(300).getEpochSecond())));
        String payload = header + "." + claims;
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(GOOGLE.key.getPrivate());
        signature.update(payload.getBytes(StandardCharsets.US_ASCII));
        return json.writeValueAsString(Map.of("id_token", payload + "." + encode(signature.sign())));
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static Map<String, String> query(String encoded) {
        Map<String, String> params = new HashMap<>();
        for (String part : encoded.split("&")) {
            String[] pair = part.split("=", 2);
            params.put(pair[0], URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
        }
        return params;
    }

    private static final class MockGoogle {
        private final HttpServer server;
        private final KeyPair key;
        private final AtomicInteger exchanges = new AtomicInteger();
        private final AtomicReference<String> response = new AtomicReference<>();
        private final AtomicReference<String> challenge = new AtomicReference<>();

        private MockGoogle() {
            try {
                var generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                key = generator.generateKeyPair();
                RSAPublicKey publicKey = (RSAPublicKey) key.getPublic();
                String jwks = "{\"keys\":[{\"kty\":\"RSA\",\"alg\":\"RS256\",\"kid\":\"mock-key\",\"n\":\""
                    + unsigned(publicKey.getModulus()) + "\",\"e\":\"" + unsigned(publicKey.getPublicExponent()) + "\"}]}";
                server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
                server.createContext("/keys", exchange -> send(exchange, 200, jwks));
                server.createContext("/token", exchange -> {
                    exchanges.incrementAndGet();
                    var params = query(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    try {
                        String hash = encode(java.security.MessageDigest.getInstance("SHA-256")
                            .digest(params.getOrDefault("code_verifier", "").getBytes(StandardCharsets.US_ASCII)));
                        if (!hash.equals(challenge.get()) || !GOOGLE_CLIENT.equals(params.get("client_id"))) {
                            send(exchange, 400, "{}");
                            return;
                        }
                    } catch (java.security.GeneralSecurityException ex) {
                        throw new IllegalStateException(ex);
                    }
                    send(exchange, 200, response.get());
                });
                server.start();
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }

        private String url(String path) {
            return "http://localhost:" + server.getAddress().getPort() + path;
        }

        private static String unsigned(BigInteger value) {
            byte[] bytes = value.toByteArray();
            return encode(bytes[0] == 0 ? java.util.Arrays.copyOfRange(bytes, 1, bytes.length) : bytes);
        }

        private static void send(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws java.io.IOException {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("content-type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        }
    }

    private static final class MockSmtp {
        private final ServerSocket server;
        private final Map<String, BlockingQueue<String>> messages = new ConcurrentHashMap<>();

        private MockSmtp() {
            try {
                server = new ServerSocket(0);
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
            Thread.ofVirtual().start(() -> {
                while (!server.isClosed()) {
                    try (Socket socket = server.accept()) {
                        receive(socket);
                    } catch (IOException ex) {
                        if (!server.isClosed()) throw new IllegalStateException(ex);
                    }
                }
            });
        }

        private void receive(Socket socket) throws IOException {
            socket.setSoTimeout(3000);
            var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            var output = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.US_ASCII));
            reply(output, "220 mock-smtp ready");
            String recipient = null;
            String line;
            while ((line = input.readLine()) != null) {
                if (line.startsWith("RCPT TO:<")) {
                    recipient = line.substring("RCPT TO:<".length(), line.indexOf('>'));
                } else if (line.equals("DATA")) {
                    reply(output, "354 Send data");
                    StringBuilder message = new StringBuilder();
                    while ((line = input.readLine()) != null && !line.equals(".")) message.append(line).append('\n');
                    if (recipient != null) messages.computeIfAbsent(recipient, key -> new LinkedBlockingQueue<>()).add(message.toString());
                } else if (line.equals("QUIT")) {
                    reply(output, "221 Goodbye");
                    return;
                }
                reply(output, "250 OK");
            }
        }

        private static void reply(BufferedWriter output, String line) throws IOException {
            output.write(line + "\r\n");
            output.flush();
        }

        private String readToken(String email, String path) throws InterruptedException {
            String raw = messages.computeIfAbsent(email, key -> new LinkedBlockingQueue<>()).poll(10, TimeUnit.SECONDS);
            assertThat(raw).isNotNull();
            String body = raw.replaceAll("=\\n", "").replace("=3D", "=");
            var link = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(ORIGIN + path + "#token=") + "([A-Za-z0-9_-]{43})")
                .matcher(body);
            assertThat(link.find()).isTrue();
            return link.group(1);
        }
    }

    private record Link(String state, String nonce, String challenge) {}

    private void setToken(UUID userId, String purpose, String token, int durationMinutes) throws Exception {
        String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(token.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        jdbc.update("""
            INSERT INTO auth_email_tokens (user_id, purpose, token_hash, expires_at, auth_revision)
            SELECT id, ?, ?, now() + (? * INTERVAL '1 minute'), auth_revision FROM users WHERE id = ?
            ON CONFLICT (user_id, purpose) DO UPDATE SET token_hash = EXCLUDED.token_hash,
                expires_at = EXCLUDED.expires_at, auth_revision = EXCLUDED.auth_revision
            """, purpose, hash, durationMinutes, userId);
    }

    private static String token() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String email() {
        return UUID.randomUUID() + "@example.test";
    }

    private HttpResponse<String> login(String email, String password, Session session) throws Exception {
        return post("login", Map.of("email", email, "password", password), session);
    }

    private Session csrf(String cookie) throws Exception {
        var response = get("csrf", cookie);
        return new Session(cookie == null ? sessionCookie(response) : cookie,
            body(response).path("data").path("token").asString());
    }

    private HttpResponse<String> get(String path, String cookie) throws Exception {
        var builder = request(path).GET();
        if (cookie != null) builder.header("Cookie", cookie);
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, Map<String, String> payload, Session session) throws Exception {
        var request = request(path).header("Origin", ORIGIN).header("Cookie", session.cookie())
            .header("X-CSRF-TOKEN", session.csrf()).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/" + path))
            .timeout(Duration.ofSeconds(10));
    }

    private JsonNode body(HttpResponse<String> response) throws Exception {
        return json.readTree(response.body());
    }

    private String sessionCookie(HttpResponse<?> response) {
        return response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
    }

    private record Session(String cookie, String csrf) {}
}
