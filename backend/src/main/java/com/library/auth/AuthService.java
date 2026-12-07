package com.library.auth;

import com.library.auth.AuthDtos.LoginRequest;
import com.library.auth.AuthDtos.RegisterRequest;
import com.library.auth.AuthDtos.UserDto;
import com.library.common.api.ApiException;
import com.library.security.DatabaseRateLimiter;
import com.library.security.LibraryUserPrincipal;
import com.library.security.PasswordPolicyValidator;
import com.library.security.RateLimitExceededException;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnWebApplication
public class AuthService {

    public static final int LOGIN_ACCOUNT_MAX_FAILURES = 5;
    public static final int LOGIN_IP_MAX_FAILURES = 15;
    public static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);

    public static final int REGISTER_IP_MAX_ATTEMPTS = 5;
    public static final Duration REGISTER_WINDOW = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicyValidator passwordPolicyValidator;
    private final DatabaseRateLimiter rateLimiter;
    private final AuthenticationManager authenticationManager;
    private final AccountEmailService accountEmails;
    private final boolean requireEmailForRegistration;

    public AuthService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        PasswordPolicyValidator passwordPolicyValidator,
        DatabaseRateLimiter rateLimiter,
        AuthenticationManager authenticationManager,
        AccountEmailService accountEmails,
        @Value("${app.auth.email.required-for-registration:false}") boolean requireEmailForRegistration
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicyValidator = passwordPolicyValidator;
        this.rateLimiter = rateLimiter;
        this.authenticationManager = authenticationManager;
        this.accountEmails = accountEmails;
        this.requireEmailForRegistration = requireEmailForRegistration;
    }

    /**
     * Intentionally non-transactional at the outer boundary:
     * 1. Rate-limit increment commits immediately via REQUIRES_NEW (never rolled back on 422/409).
     * 2. Argon2id hashing runs without holding a Hikari DB connection.
     * 3. User persistence executes in repository transaction with UNIQUE constraint protection.
     */
    public UserDto register(RegisterRequest request, String clientIp) {
        if (requireEmailForRegistration && !accountEmails.isEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_UNAVAILABLE",
                "Đăng ký bằng email đang tạm ngừng. Vui lòng thử lại sau.");
        }
        rateLimiter.consumeOrThrow("register_ip", clientIp, REGISTER_IP_MAX_ATTEMPTS, REGISTER_WINDOW);

        String trimmedName = request.displayName() == null ? "" : request.displayName().trim();
        String normalizedEmail = User.normalizeEmail(request.email());

        Map<String, List<String>> fieldErrors = new LinkedHashMap<>();
        if (trimmedName.isEmpty() || trimmedName.length() > 100) {
            fieldErrors.put("displayName", List.of("Tên hiển thị phải từ 1 đến 100 ký tự."));
        }
        List<String> passwordErrors = passwordPolicyValidator.validate(request.password(), normalizedEmail);
        if (!passwordErrors.isEmpty()) {
            fieldErrors.put("password", passwordErrors);
        }
        if (!fieldErrors.isEmpty()) {
            throw new ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "VALIDATION_ERROR",
                "Dữ liệu đăng ký không hợp lệ.",
                fieldErrors
            );
        }

        boolean verifyEmail = accountEmails.isEnabled();
        if (!verifyEmail && userRepository.existsByEmail(normalizedEmail)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "REGISTRATION_CONFLICT",
                "Không thể đăng ký với địa chỉ email này."
            );
        }

        String hash = passwordEncoder.encode(request.password());
        if (verifyEmail && userRepository.existsByEmail(normalizedEmail)) return null;
        User user = new User(null, normalizedEmail, hash, trimmedName, UserRole.READER);
        if (verifyEmail) user.requireEmailVerification();
        try {
            User saved = userRepository.saveAndFlush(user);
            if (verifyEmail) accountEmails.sendRegistrationVerification(saved.getEmail());
            return UserDto.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (verifyEmail && userRepository.existsByEmail(normalizedEmail)) return null;
            throw new ApiException(
                HttpStatus.CONFLICT,
                "REGISTRATION_CONFLICT",
                "Không thể đăng ký với địa chỉ email này."
            );
        }
    }

    /**
     * Uses atomic reserve-before-verify rate limiting so concurrent bursts are serialized by PostgreSQL
     * and rejected with 429 BEFORE spending Argon2id CPU. Successful logins reset the account bucket
     * and refund the reserved IP slot.
     */
    public Authentication authenticate(LoginRequest request, boolean adminOnly, String clientIp) {
        String normalizedEmail = User.normalizeEmail(request.email());

        rateLimiter.consumeOrThrow("login_acct", normalizedEmail, LOGIN_ACCOUNT_MAX_FAILURES, LOGIN_WINDOW);
        try {
            rateLimiter.consumeOrThrow("login_ip", clientIp, LOGIN_IP_MAX_FAILURES, LOGIN_WINDOW);
        } catch (RateLimitExceededException ex) {
            rateLimiter.decrement("login_acct", normalizedEmail);
            throw ex;
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(normalizedEmail, request.password())
            );
        } catch (LockedException ex) {
            // Reached only AFTER Argon2id password matched (no account-status enumeration on wrong password)
            throw new ApiException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_LOCKED",
                "Tài khoản của bạn đã bị khóa. Bạn vẫn có thể đọc các chương công khai."
            );
        } catch (AuthenticationException ex) {
            throw new ApiException(
                HttpStatus.UNAUTHORIZED,
                "INVALID_CREDENTIALS",
                "Email hoặc mật khẩu không chính xác."
            );
        }

        LibraryUserPrincipal principal = (LibraryUserPrincipal) authentication.getPrincipal();
        if (adminOnly && principal.getRole() != UserRole.ADMIN) {
            throw new ApiException(
                HttpStatus.FORBIDDEN,
                "FORBIDDEN",
                "Tài khoản này không có quyền truy cập trang quản trị."
            );
        }

        rateLimiter.reset("login_acct", normalizedEmail);
        rateLimiter.decrement("login_ip", clientIp);
        if (principal.needsEmailVerification()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_VERIFICATION_REQUIRED",
                "Vui lòng mở email xác minh trước khi đăng nhập.");
        }
        return authentication;
    }

    @Transactional(readOnly = true)
    public UserDto getCurrentUser(UUID userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(
                HttpStatus.UNAUTHORIZED,
                "SESSION_EXPIRED",
                "Phiên đăng nhập không còn hợp lệ. Vui lòng đăng nhập lại."
            ));
        return UserDto.from(user);
    }
}
