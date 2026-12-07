package com.library.auth;

import com.library.common.api.ApiException;
import com.library.security.DatabaseRateLimiter;
import com.library.security.PasswordPolicyValidator;
import com.library.security.RateLimitExceededException;
import com.library.security.SessionRevocationService;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserStatus;
import jakarta.annotation.PreDestroy;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@ConditionalOnWebApplication
public class AccountEmailService {

    private static final Logger LOG = LoggerFactory.getLogger(AccountEmailService.class);
    private static final Duration MAIL_WINDOW = Duration.ofHours(1);
    private static final Duration CONSUME_WINDOW = Duration.ofMinutes(15);

    private final boolean enabled;
    private final String origin;
    private final String from;
    private final JavaMailSender sender;
    private final ThreadPoolTaskExecutor deliveryExecutor;
    private final JdbcTemplate jdbc;
    private final UserRepository users;
    private final DatabaseRateLimiter rateLimiter;
    private final PasswordEncoder passwords;
    private final PasswordPolicyValidator passwordPolicy;
    private final SessionRevocationService sessions;
    private final TransactionTemplate transaction;

    public AccountEmailService(
        @Value("${app.auth.email.enabled:false}") boolean enabled,
        @Value("${app.origin}") String origin,
        @Value("${app.auth.email.from}") String from,
        @Value("${spring.mail.host:}") String mailHost,
        ObjectProvider<JavaMailSender> senderProvider,
        JdbcTemplate jdbc,
        UserRepository users,
        DatabaseRateLimiter rateLimiter,
        PasswordEncoder passwords,
        PasswordPolicyValidator passwordPolicy,
        SessionRevocationService sessions,
        PlatformTransactionManager transactionManager
    ) {
        this.enabled = enabled;
        this.origin = origin.replaceAll("/+$", "");
        this.from = from;
        this.sender = enabled ? senderProvider.getIfAvailable() : null;
        if (enabled && (sender == null || mailHost.isBlank() || from.isBlank())) {
            throw new IllegalStateException("SMTP host and sender are required when account email is enabled.");
        }
        this.deliveryExecutor = new ThreadPoolTaskExecutor();
        deliveryExecutor.setCorePoolSize(1);
        deliveryExecutor.setMaxPoolSize(1);
        deliveryExecutor.setQueueCapacity(100);
        deliveryExecutor.setThreadNamePrefix("account-mail-");
        deliveryExecutor.initialize();
        this.jdbc = jdbc;
        this.users = users;
        this.rateLimiter = rateLimiter;
        this.passwords = passwords;
        this.passwordPolicy = passwordPolicy;
        this.sessions = sessions;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public boolean isEnabled() { return enabled; }

    public void sendRegistrationVerification(String email) {
        enqueue(email, Purpose.VERIFY, null);
    }

    public void requestVerification(String email, String ip, UUID viewerId) {
        request(email, ip, Purpose.VERIFY, viewerId);
    }

    public void requestReset(String email, String ip) {
        request(email, ip, Purpose.RESET, null);
    }

    private void request(String rawEmail, String ip, Purpose purpose, UUID viewerId) {
        requireEnabled();
        String email = User.normalizeEmail(rawEmail);
        rateLimiter.consumeOrThrow(purpose.key + "_mail_ip", ip, 20, MAIL_WINDOW);
        try {
            rateLimiter.consumeOrThrow(purpose.key + "_mail_acct", email, 3, MAIL_WINDOW);
        } catch (RateLimitExceededException ex) {
            return;
        }
        enqueue(email, purpose, viewerId);
    }

    private void enqueue(String email, Purpose purpose, UUID viewerId) {
        try {
            deliveryExecutor.execute(() -> {
                try {
                    issueAndSend(email, purpose, viewerId);
                } catch (RuntimeException ex) {
                    LOG.warn("Account email delivery failed ({}, {}).", purpose, ex.getClass().getSimpleName());
                }
            });
        } catch (TaskRejectedException ex) {
            LOG.warn("Account email delivery queue is full.");
        }
    }

    private void issueAndSend(String email, Purpose purpose, UUID viewerId) {
        String token = AuthSecrets.randomToken();
        Boolean setupPassword = transaction.execute(status -> {
            User user = users.findByEmailForUpdate(email).orElse(null);
            if (!eligible(user, purpose, viewerId)) return null;

            jdbc.update("""
                INSERT INTO auth_email_tokens (user_id, purpose, token_hash, expires_at, auth_revision)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (user_id, purpose) DO UPDATE SET token_hash = EXCLUDED.token_hash,
                    expires_at = EXCLUDED.expires_at, auth_revision = EXCLUDED.auth_revision
                """, user.getId(), purpose.key, AuthSecrets.hash(token),
                Timestamp.from(Instant.now().plus(purpose.ttl)), user.getAuthRevision());
            return purpose == Purpose.VERIFY && user.needsEmailVerification();
        });
        if (setupPassword == null) return;

        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject(purpose.subject);
        message.setText(purpose.subject + " bằng liên kết sau:\n\n" + origin + purpose.path + "#token=" + token
            + "\n\nLiên kết chỉ sử dụng được một lần. Nếu bạn không yêu cầu, hãy bỏ qua thư này.");
        sender.send(message);
    }

    public void verify(String token, String password, String ip, UUID viewerId) {
        rateLimiter.consumeOrThrow("verify_email_token_ip", ip, 30, CONSUME_WINDOW);
        String hash = AuthSecrets.hash(token);
        var snapshot = findToken(hash, Purpose.VERIFY);
        boolean updatingPassword = snapshot.enrollment() && password != null && !password.isBlank();
        String passwordHash = updatingPassword ? encodeNewPassword(password, snapshot.email()) : null;
        transaction.executeWithoutResult(status -> {
            User user = lockEligible(snapshot.userId, Purpose.VERIFY, viewerId);
            consume(hash, user, Purpose.VERIFY);
            if (passwordHash != null && user.needsEmailVerification()) {
                user.setPasswordHash(passwordHash);
                user.incrementAuthRevision();
            }
            user.verifyEmail();
        });
    }

    public void reset(String token, String newPassword, String ip) {
        rateLimiter.consumeOrThrow("reset_password_token_ip", ip, 15, CONSUME_WINDOW);
        String hash = AuthSecrets.hash(token);
        var snapshot = findToken(hash, Purpose.RESET);
        String newHash = encodeNewPassword(newPassword, snapshot.email());
        transaction.executeWithoutResult(status -> {
            User user = lockEligible(snapshot.userId, Purpose.RESET, null);
            consume(hash, user, Purpose.RESET);
            user.setPasswordHash(newHash);
            user.incrementAuthRevision();
            sessions.scheduleSessionCleanup(user.getId());
        });
    }

    private String encodeNewPassword(String password, String email) {
        List<String> errors = passwordPolicy.validate(password, email);
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VALIDATION_ERROR",
                "Mật khẩu chưa đáp ứng yêu cầu bảo mật.", Map.of("password", errors));
        }
        return passwords.encode(password);
    }

    private TokenOwner findToken(String hash, Purpose purpose) {
        return jdbc.query("""
            SELECT u.id, u.email, (u.email_verification_required AND u.email_verified_at IS NULL) AS enrollment
            FROM auth_email_tokens t JOIN users u ON u.id = t.user_id
            WHERE t.token_hash = ? AND t.purpose = ? AND t.expires_at > now() AND u.status = 'active'
                AND (? = 'verify_email' OR (u.email_verified_at IS NOT NULL AND t.auth_revision = u.auth_revision))
            """, (row, index) -> new TokenOwner(row.getObject("id", UUID.class), row.getString("email"), row.getBoolean("enrollment")),
            hash, purpose.key, purpose.key).stream().findFirst().orElseThrow(AccountEmailService::invalidToken);
    }

    private User lockEligible(UUID userId, Purpose purpose, UUID viewerId) {
        User user = users.findByIdForUpdate(userId).orElse(null);
        if (!eligible(user, purpose, viewerId)) throw invalidToken();
        return user;
    }

    private static boolean eligible(User user, Purpose purpose, UUID viewerId) {
        if (user == null || user.getStatus() != UserStatus.ACTIVE) return false;
        if (purpose == Purpose.RESET) return user.isEmailVerified();
        return !user.isEmailVerified() && (user.needsEmailVerification() || user.getId().equals(viewerId));
    }

    private void consume(String hash, User user, Purpose purpose) {
        int deleted = jdbc.update("""
            DELETE FROM auth_email_tokens WHERE token_hash = ? AND user_id = ? AND purpose = ?
                AND expires_at > clock_timestamp() AND (? = 'verify_email' OR auth_revision = ?)
            """, hash, user.getId(), purpose.key, purpose.key, user.getAuthRevision());
        if (deleted != 1) throw invalidToken();
    }

    private void requireEnabled() {
        if (!enabled) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_UNAVAILABLE",
            "Tính năng gửi email chưa sẵn sàng.");
    }

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INVALID_EMAIL_TOKEN",
            "Liên kết không hợp lệ hoặc đã hết hạn. Vui lòng yêu cầu liên kết mới.");
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 3_600_000)
    void removeExpiredTokens() {
        jdbc.update("DELETE FROM auth_email_tokens WHERE expires_at <= now()");
    }

    @PreDestroy
    void stopDelivery() {
        deliveryExecutor.shutdown();
    }

    private record TokenOwner(UUID userId, String email, boolean enrollment) {}

    private enum Purpose {
        VERIFY("verify_email", Duration.ofHours(24), "/verify-email", "Xác minh email Library"),
        RESET("reset_password", Duration.ofMinutes(30), "/reset-password", "Đặt lại mật khẩu Library");

        private final String key;
        private final Duration ttl;
        private final String path;
        private final String subject;

        Purpose(String key, Duration ttl, String path, String subject) {
            this.key = key;
            this.ttl = ttl;
            this.path = path;
            this.subject = subject;
        }
    }
}
