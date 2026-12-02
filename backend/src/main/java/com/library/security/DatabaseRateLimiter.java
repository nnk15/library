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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * PostgreSQL-backed rate limiter storing HMAC-SHA256 hashed keys in table `rate_limits` (Architecture v1.3 §5.1).
 *
 * All write operations execute in an independent REQUIRES_NEW transaction so rate-limit increments
 * are never rolled back when outer business operations fail (e.g. 422/409 during registration),
 * and PostgreSQL's row lock on PRIMARY KEY (key) serializes concurrent bursts atomically.
 */
@Service
public class DatabaseRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(DatabaseRateLimiter.class);
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private static final String UPSERT_SQL = """
        INSERT INTO rate_limits (key, request_count, reset_at)
        VALUES (?, 1, ?)
        ON CONFLICT (key) DO UPDATE SET
            request_count = CASE
                WHEN rate_limits.reset_at <= NOW() THEN 1
                ELSE LEAST(rate_limits.request_count + 1, 1000000)
            END,
            reset_at = CASE
                WHEN rate_limits.reset_at <= NOW() THEN EXCLUDED.reset_at
                ELSE rate_limits.reset_at
            END
        RETURNING request_count, reset_at
        """;

    private static final String DECREMENT_SQL = """
        UPDATE rate_limits
        SET request_count = GREATEST(request_count - 1, 0)
        WHERE key = ? AND reset_at > NOW()
        """;

    private static final String DELETE_SQL = "DELETE FROM rate_limits WHERE key = ?";
    private static final String PURGE_EXPIRED_SQL = "DELETE FROM rate_limits WHERE reset_at <= NOW()";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate requiresNewTx;
    private final byte[] secretBytes;

    public DatabaseRateLimiter(
        JdbcTemplate jdbcTemplate,
        PlatformTransactionManager transactionManager,
        @Value("${app.security.rate-limit-secret}") String secret
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Atomically reserves/consumes 1 attempt in an independent transaction (REQUIRES_NEW)
     * and throws RateLimitExceededException if the new count exceeds maxAttempts.
     * Because the increment commits before throwing, failed requests (422/409/401)
     * remain permanently counted and concurrent bursts are serialized by PostgreSQL.
     */
    public void consumeOrThrow(String scope, String rawIdentifier, int maxAttempts, Duration window) {
        BucketState state = increment(scope, rawIdentifier, window);
        if (state.count() > maxAttempts) {
            throw new RateLimitExceededException(
                "Quá nhiều lần thao tác liên tiếp. Vui lòng thử lại sau ít phút.",
                retryAfterSeconds(state.resetAt())
            );
        }
    }

    /**
     * Refunds 1 previously reserved slot (e.g., when a login succeeds so valid logins do not consume IP failure quota).
     */
    public void decrement(String scope, String rawIdentifier) {
        String key = hashKey(scope, rawIdentifier);
        requiresNewTx.executeWithoutResult(status -> jdbcTemplate.update(DECREMENT_SQL, key));
    }

    /**
     * Resets a rate-limit bucket (e.g., clears account failure counter after successful login).
     */
    public void reset(String scope, String rawIdentifier) {
        String key = hashKey(scope, rawIdentifier);
        requiresNewTx.executeWithoutResult(status -> jdbcTemplate.update(DELETE_SQL, key));
    }

    /**
     * Periodically purges expired rate_limits rows (utilizing ix_rate_limits_reset_at)
     * so stale one-off keys do not accumulate over time.
     */
    @Scheduled(
        fixedDelayString = "${app.security.rate-limit-cleanup-ms:3600000}",
        initialDelayString = "${app.security.rate-limit-cleanup-ms:3600000}"
    )
    public int purgeExpiredBuckets() {
        Integer deleted = requiresNewTx.execute(status -> jdbcTemplate.update(PURGE_EXPIRED_SQL));
        int count = deleted == null ? 0 : deleted;
        if (count > 0) {
            log.debug("Purged {} expired rate_limits rows", count);
        }
        return count;
    }

    private BucketState increment(String scope, String rawIdentifier, Duration window) {
        String key = hashKey(scope, rawIdentifier);
        Instant nextReset = Instant.now().plus(window);
        BucketState result = requiresNewTx.execute(status -> {
            List<BucketState> rows = jdbcTemplate.query(
                UPSERT_SQL,
                (rs, rowNum) -> new BucketState(rs.getInt("request_count"), rs.getTimestamp("reset_at").toInstant()),
                key,
                Timestamp.from(nextReset)
            );
            return rows.getFirst();
        });
        if (result == null) {
            throw new IllegalStateException("Rate limiter upsert returned no state");
        }
        return result;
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
