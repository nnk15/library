package com.library.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * PostgreSQL-backed rate limiter storing HMAC-SHA256 hashed keys in table `rate_limits` (Architecture v1.3 §5.1).
 * Raw emails and client IPs are never stored in plaintext.
 */
@Service
public class DatabaseRateLimiter {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private static final String UPSERT_SQL = """
        INSERT INTO rate_limits (key, request_count, reset_at)
        VALUES (?, 1, ?)
        ON CONFLICT (key) DO UPDATE SET
            request_count = CASE
                WHEN rate_limits.reset_at <= NOW() THEN 1
                ELSE rate_limits.request_count + 1
            END,
            reset_at = CASE
                WHEN rate_limits.reset_at <= NOW() THEN EXCLUDED.reset_at
                ELSE rate_limits.reset_at
            END
        RETURNING request_count, reset_at
        """;

    private static final String CHECK_SQL = """
        SELECT request_count, reset_at
        FROM rate_limits
        WHERE key = ? AND reset_at > NOW()
        """;

    private static final String DELETE_SQL = "DELETE FROM rate_limits WHERE key = ?";

    private final JdbcTemplate jdbcTemplate;
    private final byte[] secretBytes;

    public DatabaseRateLimiter(
        JdbcTemplate jdbcTemplate,
        @Value("${app.security.rate-limit-secret}") String secret
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Checks whether a bucket has already reached or exceeded maxAttempts without incrementing.
     * Used before Argon2id verification on login to reject already-locked buckets immediately.
     */
    public void ensureNotExceeded(String scope, String rawIdentifier, int maxAttempts) {
        String key = hashKey(scope, rawIdentifier);
        List<BucketState> rows = jdbcTemplate.query(
            CHECK_SQL,
            (rs, rowNum) -> new BucketState(rs.getInt("request_count"), rs.getTimestamp("reset_at").toInstant()),
            key
        );
        if (!rows.isEmpty()) {
            BucketState state = rows.getFirst();
            if (state.count() >= maxAttempts) {
                throw new RateLimitExceededException(
                    "Bạn thao tác quá nhiều lần. Vui lòng thử lại sau ít phút.",
                    retryAfterSeconds(state.resetAt())
                );
            }
        }
    }

    /**
     * Atomically increments the bucket and throws RateLimitExceededException if the new count exceeds maxAttempts.
     * Used for register, upload, history, and change-password endpoints.
     */
    public void consumeOrThrow(String scope, String rawIdentifier, int maxAttempts, Duration window) {
        BucketState state = increment(scope, rawIdentifier, window);
        if (state.count() > maxAttempts) {
            throw new RateLimitExceededException(
                "Bạn thao tác quá nhiều lần. Vui lòng thử lại sau ít phút.",
                retryAfterSeconds(state.resetAt())
            );
        }
    }

    /**
     * Records a failed attempt (e.g., failed login) without throwing immediately on the Nth failure,
     * or throws RateLimitExceededException once count exceeds maxAttempts.
     */
    public void recordFailure(String scope, String rawIdentifier, int maxAttempts, Duration window) {
        BucketState state = increment(scope, rawIdentifier, window);
        if (state.count() > maxAttempts) {
            throw new RateLimitExceededException(
                "Quá nhiều lần đăng nhập thất bại. Vui lòng thử lại sau ít phút.",
                retryAfterSeconds(state.resetAt())
            );
        }
    }

    /**
     * Resets a rate-limit bucket (e.g., clears account failure counter after successful login).
     */
    public void reset(String scope, String rawIdentifier) {
        jdbcTemplate.update(DELETE_SQL, hashKey(scope, rawIdentifier));
    }

    private BucketState increment(String scope, String rawIdentifier, Duration window) {
        String key = hashKey(scope, rawIdentifier);
        Instant nextReset = Instant.now().plus(window);
        List<BucketState> rows = jdbcTemplate.query(
            UPSERT_SQL,
            (rs, rowNum) -> new BucketState(rs.getInt("request_count"), rs.getTimestamp("reset_at").toInstant()),
            key,
            Timestamp.from(nextReset)
        );
        return rows.getFirst();
    }

    private long retryAfterSeconds(Instant resetAt) {
        long seconds = Duration.between(Instant.now(), resetAt).getSeconds();
        return Math.max(1L, seconds + 1L);
    }

    String hashKey(String scope, String rawIdentifier) {
        String normalizedScope = scope.trim().toLowerCase(Locale.ROOT);
        String normalizedId = rawIdentifier == null ? "" : rawIdentifier.trim().toLowerCase(Locale.ROOT);
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal((normalizedScope + ":" + normalizedId).getBytes(StandardCharsets.UTF_8));
            String prefix = normalizedScope.length() > 32 ? normalizedScope.substring(0, 32) : normalizedScope;
            return prefix + ":" + HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to compute HMAC-SHA256 rate-limit key", ex);
        }
    }

    private record BucketState(int count, Instant resetAt) {
    }
}
