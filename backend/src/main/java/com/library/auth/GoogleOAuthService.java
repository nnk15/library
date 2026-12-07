package com.library.auth;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.library.auth.AuthDtos.GoogleStartRequest;
import com.library.common.api.ApiException;
import com.library.security.DatabaseRateLimiter;
import com.library.security.LibraryUserPrincipal;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import com.library.user.UserStatus;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@ConditionalOnWebApplication
public class GoogleOAuthService {

    private static final String GOOGLE_ISSUER = "https://accounts.google.com";
    private static final String GOOGLE_AUTHORIZATION = GOOGLE_ISSUER + "/o/oauth2/v2/auth";
    private static final String CALLBACK = "/api/v1/auth/google/callback";
    private static final String LOGIN_ERROR = "/login?google=error";
    private static final String PROFILE = "/account/profile";
    private static final String LINK_ERROR = PROFILE + "?google=error";
    private static final Duration STATE_LIFETIME = Duration.ofMinutes(10);
    private static final List<String> READER_PATHS = List.of(
        "/books", PROFILE, "/account/password", "/account/bookshelf", "/account/history", "/account/notes", "/account/insights",
        "/about", "/terms", "/privacy", "/credits"
    );

    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String tokenUri;
    private final RestClient http;
    private final NimbusJwtDecoder decoder;
    private final JdbcTemplate jdbc;
    private final DatabaseRateLimiter rateLimiter;
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;

    public GoogleOAuthService(
        @Value("${app.auth.google.client-id:}") String clientId,
        @Value("${app.auth.google.client-secret:}") String clientSecret,
        @Value("${app.origin}") String origin,
        @Value("${app.auth.google.token-uri:https://oauth2.googleapis.com/token}") String tokenUri,
        @Value("${app.auth.google.jwk-uri:https://www.googleapis.com/oauth2/v3/certs}") String jwkUri,
        JdbcTemplate jdbc,
        DatabaseRateLimiter rateLimiter,
        UserRepository users,
        PasswordEncoder passwords,
        PlatformTransactionManager transactionManager
    ) {
        this.clientId = clientId.trim();
        this.clientSecret = clientSecret.trim();
        this.redirectUri = origin.replaceAll("/+$", "") + CALLBACK;
        this.tokenUri = tokenUri;
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
        this.users = users;
        this.passwords = passwords;
        this.transaction = new TransactionTemplate(transactionManager);

        var network = new SimpleClientHttpRequestFactory();
        network.setConnectTimeout(Duration.ofSeconds(3));
        network.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(network).build();
        this.decoder = NimbusJwtDecoder.withJwkSetUri(jwkUri).restOperations(new RestTemplate(network)).build();
    }

    public boolean isEnabled() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    public String start(GoogleStartRequest request, LibraryUserPrincipal principal, String sessionId, String ip) {
        if (!isEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_UNAVAILABLE", "Đăng nhập Google chưa sẵn sàng.");
        }
        boolean linking = request.mode().equals("link");
        if (linking && (principal == null || principal.getRole() != UserRole.READER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "GOOGLE_LINK_FORBIDDEN", "Vui lòng đăng nhập tài khoản Độc giả để liên kết Google.");
        }
        if (!linking && principal != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_SIGNED_IN", "Vui lòng đăng xuất trước khi đổi tài khoản.");
        }
        rateLimiter.consumeOrThrow("google_start_ip", ip, 25, Duration.ofMinutes(15));
        String state = AuthSecrets.randomToken();
        String nonce = AuthSecrets.randomToken();
        String verifier = AuthSecrets.randomToken();
        jdbc.update("""
            INSERT INTO auth_google_states (state_hash, session_hash, nonce, code_verifier, next_path,
                link_user_id, link_auth_revision, expires_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, AuthSecrets.hash(state), AuthSecrets.hash(sessionId), nonce, verifier, readerDestination(request.next()),
            linking ? principal.getId() : null, linking ? principal.getAuthRevision() : null,
            Timestamp.from(Instant.now().plus(STATE_LIFETIME)));

        return UriComponentsBuilder.fromUriString(GOOGLE_AUTHORIZATION)
            .queryParam("client_id", clientId)
            .queryParam("redirect_uri", redirectUri)
            .queryParam("response_type", "code")
            .queryParam("scope", "openid email profile")
            .queryParam("state", state)
            .queryParam("nonce", nonce)
            .queryParam("code_challenge", AuthSecrets.pkceChallenge(verifier))
            .queryParam("code_challenge_method", "S256")
            .queryParam("prompt", "select_account")
            .build().encode().toUriString();
    }

    public Result finish(String state, String code, String error, String sessionId, LibraryUserPrincipal principal) {
        if (!isEnabled() || sessionId == null || state == null || !state.matches("[A-Za-z0-9_-]{43}")) {
            return new Result(LOGIN_ERROR, null);
        }
        var stored = consumeState(state, sessionId);
        if (stored == null) return new Result(LOGIN_ERROR, null);

        boolean linking = stored.linkUserId != null;
        String failure = linking ? LINK_ERROR : LOGIN_ERROR;
        if (error != null || code == null || code.isBlank() || code.length() > 2048) {
            return new Result(failure, null);
        }
        if (linking && (principal == null || !principal.getId().equals(stored.linkUserId)
            || principal.getAuthRevision() != stored.linkAuthRevision || principal.getRole() != UserRole.READER)) {
            return new Result(failure, null);
        }
        if (!linking && principal != null) return new Result(failure, null);

        try {
            GoogleIdentity identity = exchange(code, stored);
            if (linking) {
                boolean linked = Boolean.TRUE.equals(transaction.execute(status -> link(stored, identity.subject)));
                return new Result(linked ? PROFILE + "?google=linked" : failure, null);
            }
            User reader = resolveReader(identity);
            if (!usableReader(reader)) return new Result(failure, null);
            var authenticatedPrincipal = LibraryUserPrincipal.from(reader);
            authenticatedPrincipal.eraseCredentials();
            Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                authenticatedPrincipal, null, authenticatedPrincipal.getAuthorities());
            return new Result(readerDestination(stored.nextPath), authentication);
        } catch (JwtException | RestClientException | DataIntegrityViolationException | IllegalArgumentException ex) {
            return new Result(failure, null);
        }
    }

    private StoredState consumeState(String state, String sessionId) {
        return jdbc.query("""
            DELETE FROM auth_google_states WHERE state_hash = ? AND session_hash = ? AND expires_at > now()
            RETURNING nonce, code_verifier, next_path, link_user_id, link_auth_revision
            """, (row, index) -> new StoredState(row.getString("nonce"), row.getString("code_verifier"),
                row.getString("next_path"), row.getObject("link_user_id", UUID.class), row.getLong("link_auth_revision")),
            AuthSecrets.hash(state), AuthSecrets.hash(sessionId)).stream().findFirst().orElse(null);
    }

    private GoogleIdentity exchange(String code, StoredState state) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("code", code);
        form.add("code_verifier", state.verifier);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");
        TokenResponse response = http.post().uri(tokenUri).contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form).retrieve().body(TokenResponse.class);
        if (response == null || response.idToken == null) throw rejectedIdentity();
        Jwt jwt = decoder.decode(response.idToken);
        List<String> audiences = jwt.getAudience();
        String issuer = jwt.getClaimAsString("iss");
        String presenter = jwt.getClaimAsString("azp");
        String subject = jwt.getSubject();
        String email = User.normalizeEmail(jwt.getClaimAsString("email"));
        if ((!GOOGLE_ISSUER.equals(issuer) && !"accounts.google.com".equals(issuer))
            || !List.of(clientId).equals(audiences)
            || (presenter != null && !clientId.equals(presenter))
            || jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())
            || !state.nonce.equals(jwt.getClaimAsString("nonce"))
            || subject == null || subject.isBlank() || subject.length() > 255
            || email == null || email.length() > 254 || !email.matches("[^@\\s]+@[^@\\s]+")
            || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))) {
            throw rejectedIdentity();
        }
        String hostedDomain = jwt.getClaimAsString("hd");
        boolean managesEmail = email.endsWith("@gmail.com") || (hostedDomain != null && !hostedDomain.isBlank());
        return new GoogleIdentity(subject, email, jwt.getClaimAsString("name"), managesEmail);
    }

    private User resolveReader(GoogleIdentity identity) {
        var existing = users.findByGoogleSubject(identity.subject);
        if (existing.isPresent()) return existing.get();
        if (!identity.managesEmail || users.existsByEmail(identity.email)) return null;

        String name = identity.name == null ? "" : identity.name.trim();
        if (name.isBlank()) name = "Độc giả Library";
        if (name.length() > 100) {
            int end = Character.isHighSurrogate(name.charAt(99)) ? 99 : 100;
            name = name.substring(0, end);
        }
        var reader = new User(null, identity.email, passwords.encode(AuthSecrets.randomToken()), name, UserRole.READER);
        reader.verifyEmail();
        reader.linkGoogle(identity.subject);
        return users.saveAndFlush(reader);
    }

    private boolean link(StoredState state, String subject) {
        User reader = users.findByIdForUpdate(state.linkUserId).orElse(null);
        if (!usableReader(reader) || reader.getAuthRevision() != state.linkAuthRevision) return false;
        if (reader.getGoogleSubject() != null) return reader.getGoogleSubject().equals(subject);
        reader.linkGoogle(subject);
        users.flush();
        return true;
    }

    private static boolean usableReader(User user) {
        return user != null && user.getRole() == UserRole.READER && user.getStatus() == UserStatus.ACTIVE
            && !user.needsEmailVerification();
    }

    private static IllegalArgumentException rejectedIdentity() {
        return new IllegalArgumentException("Google identity rejected");
    }

    private static String readerDestination(String raw) {
        if (raw == null || !raw.startsWith("/") || raw.startsWith("//") || raw.indexOf('\\') >= 0) return "/";
        try {
            URI uri = URI.create(raw).normalize();
            String path = uri.getPath();
            // Reject encoded path delimiters as some HTTP stacks decode them before routing.
            if (uri.isAbsolute() || uri.getRawAuthority() != null || path == null || !path.equals(uri.getRawPath())
                || List.of(path.split("/")).contains("..")) return "/";
            if (path.equals("/") || READER_PATHS.stream().anyMatch(prefix -> path.equals(prefix) || path.startsWith(prefix + "/"))) {
                return uri.toASCIIString();
            }
        } catch (IllegalArgumentException ex) {
            return "/";
        }
        return "/";
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 3_600_000)
    void removeExpiredStates() {
        jdbc.update("DELETE FROM auth_google_states WHERE expires_at <= now()");
    }

    public record Result(String destination, Authentication authentication) {}

    private record StoredState(String nonce, String verifier, String nextPath, UUID linkUserId, long linkAuthRevision) {}
    private record TokenResponse(@JsonProperty("id_token") String idToken) {}
    private record GoogleIdentity(String subject, String email, String name, boolean managesEmail) {}
}
