package com.library.security;

/**
 * Thrown when a client or account exceeds a PostgreSQL-backed rate limit bucket.
 * Handled by GlobalExceptionHandler as HTTP 429 RATE_LIMIT_EXCEEDED with Retry-After header.
 */
public class RateLimitExceededException extends RuntimeException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
