package com.library.auth;

import com.library.auth.AuthDtos.LoginRequest;
import com.library.auth.AuthDtos.RegisterRequest;
import com.library.auth.AuthDtos.UserDto;
import com.library.common.api.ApiException;
import com.library.security.DatabaseRateLimiter;
import com.library.security.LibraryUserPrincipal;
import com.library.security.PasswordPolicyValidator;
import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserRole;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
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

    public AuthService(
        UserRepository userRepository,
        PasswordEncoder passwordEncoder,
        PasswordPolicyValidator passwordPolicyValidator,
        DatabaseRateLimiter rateLimiter,
        AuthenticationManager authenticationManager
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicyValidator = passwordPolicyValidator;
        this.rateLimiter = rateLimiter;
        this.authenticationManager = authenticationManager;
    }

    @Transactional
    public UserDto register(RegisterRequest request, String clientIp) {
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

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "REGISTRATION_CONFLICT",
                "Không thể đăng ký với địa chỉ email này."
            );
        }

        String hash = passwordEncoder.encode(request.password());
        User user = new User(null, normalizedEmail, hash, trimmedName, UserRole.READER);
        try {
            User saved = userRepository.saveAndFlush(user);
            return UserDto.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                HttpStatus.CONFLICT,
                "REGISTRATION_CONFLICT",
                "Không thể đăng ký với địa chỉ email này."
            );
        }
    }

    public Authentication authenticate(LoginRequest request, boolean adminOnly, String clientIp) {
        String normalizedEmail = User.normalizeEmail(request.email());

        // Check existing rate-limit buckets before spending Argon2id CPU
        rateLimiter.ensureNotExceeded("login_acct", normalizedEmail, LOGIN_ACCOUNT_MAX_FAILURES);
        rateLimiter.ensureNotExceeded("login_ip", clientIp, LOGIN_IP_MAX_FAILURES);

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
            rateLimiter.recordFailure("login_acct", normalizedEmail, LOGIN_ACCOUNT_MAX_FAILURES, LOGIN_WINDOW);
            rateLimiter.recordFailure("login_ip", clientIp, LOGIN_IP_MAX_FAILURES, LOGIN_WINDOW);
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
