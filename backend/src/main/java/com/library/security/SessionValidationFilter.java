package com.library.security;

import com.library.user.User;
import com.library.user.UserRepository;
import com.library.user.UserStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Enforces on every authenticated request (BR-14, Architecture v1.3 §5.1):
 * 1. Absolute session timeout (max 7 days from login).
 * 2. Live DB check of user status == ACTIVE and auth_revision match.
 * 3. Refreshes principal metadata if displayName or role changed.
 *
 * For public read endpoints and login/register endpoints, an invalid/locked session is cleared
 * so locked users can still read public content (BR-14) or re-authenticate cleanly.
 * Registered exclusively inside SecurityFilterChain (not annotated @Component).
 */
public class SessionValidationFilter extends OncePerRequestFilter {

    public static final String ATTR_AUTH_CREATED_AT = "LIBRARY_AUTH_CREATED_AT";
    public static final String ATTR_AUTH_REVISION = "LIBRARY_AUTH_REVISION";

    private final UserRepository userRepository;
    private final JsonSecurityHandlers errorWriter;
    private final Duration absoluteTimeout;

    public SessionValidationFilter(
        UserRepository userRepository,
        JsonSecurityHandlers errorWriter,
        long absoluteTimeoutDays
    ) {
        this.userRepository = userRepository;
        this.errorWriter = errorWriter;
        this.absoluteTimeout = Duration.ofDays(absoluteTimeoutDays);
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof LibraryUserPrincipal principal) {
            HttpSession session = request.getSession(false);
            boolean publicOrAuthEntry = isPublicOrAuthEntryRequest(request);

            // 1. Absolute session timeout check (7 days)
            if (session != null) {
                Object createdObj = session.getAttribute(ATTR_AUTH_CREATED_AT);
                if (createdObj instanceof Long createdMillis) {
                    Instant createdAt = Instant.ofEpochMilli(createdMillis);
                    if (createdAt.plus(absoluteTimeout).isBefore(Instant.now())) {
                        handleInvalidSession(
                            request, response, session, publicOrAuthEntry,
                            HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED",
                            "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
                        );
                        if (!publicOrAuthEntry) {
                            return;
                        }
                        filterChain.doFilter(request, response);
                        return;
                    }
                }
            }

            // 2. Live DB check for existence, active status & auth_revision
            Optional<User> dbUserOpt = userRepository.findById(principal.getId());
            if (dbUserOpt.isEmpty()) {
                handleInvalidSession(
                    request, response, session, publicOrAuthEntry,
                    HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED",
                    "Phiên đăng nhập không còn hợp lệ. Vui lòng đăng nhập lại."
                );
                if (!publicOrAuthEntry) {
                    return;
                }
                filterChain.doFilter(request, response);
                return;
            }

            User dbUser = dbUserOpt.get();
            if (dbUser.getStatus() != UserStatus.ACTIVE) {
                handleInvalidSession(
                    request, response, session, publicOrAuthEntry,
                    HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED",
                    "Tài khoản đã bị khóa. Bạn vẫn có thể đọc nội dung công khai."
                );
                if (!publicOrAuthEntry) {
                    return;
                }
                filterChain.doFilter(request, response);
                return;
            }

            long expectedRevision = principal.getAuthRevision();
            if (session != null && session.getAttribute(ATTR_AUTH_REVISION) instanceof Long rev) {
                expectedRevision = rev;
            }
            if (dbUser.getAuthRevision() != expectedRevision) {
                handleInvalidSession(
                    request, response, session, publicOrAuthEntry,
                    HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED",
                    "Phiên đăng nhập đã bị thu hồi. Vui lòng đăng nhập lại."
                );
                if (!publicOrAuthEntry) {
                    return;
                }
                filterChain.doFilter(request, response);
                return;
            }

            // 3. Refresh principal in-request if displayName or role changed in DB
            if (!dbUser.getDisplayName().equals(principal.getDisplayName()) || dbUser.getRole() != principal.getRole()) {
                LibraryUserPrincipal refreshed = LibraryUserPrincipal.from(dbUser);
                refreshed.eraseCredentials();
                Authentication updatedAuth = UsernamePasswordAuthenticationToken.authenticated(
                    refreshed, null, refreshed.getAuthorities()
                );
                SecurityContextHolder.getContext().setAuthentication(updatedAuth);
            }
        }

        filterChain.doFilter(request, response);
    }

    private void handleInvalidSession(
        HttpServletRequest request,
        HttpServletResponse response,
        HttpSession session,
        boolean publicOrAuthEntry,
        HttpStatus status,
        String code,
        String message
    ) throws IOException {
        SecurityContextHolder.clearContext();
        // Keep the CSRF session alive for public auth POST requests.
        if (session != null && !isAuthMutationEntry(request)) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // Already invalidated
            }
        }
        if (!publicOrAuthEntry) {
            errorWriter.writeError(response, status, code, message);
        }
    }

    private boolean isPublicOrAuthEntryRequest(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String method = request.getMethod();
        if (HttpMethod.GET.matches(method)) {
            return uri.equals("/actuator/health")
                || uri.equals("/api/v1/system/ping")
                || uri.equals("/api/v1/auth/csrf")
                || uri.equals("/api/v1/auth/options")
                || uri.equals("/api/v1/auth/google/callback")
                || uri.equals("/api/v1/books")
                || uri.startsWith("/api/v1/books/")
                || uri.equals("/api/v1/categories")
                || uri.startsWith("/api/v1/categories/")
                || uri.startsWith("/api/v1/media/covers/");
        }
        return isAuthMutationEntry(request);
    }

    private boolean isAuthMutationEntry(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return HttpMethod.POST.matches(request.getMethod()) && (
            uri.equals("/api/v1/auth/login")
                || uri.equals("/api/v1/auth/admin/login")
                || uri.equals("/api/v1/auth/register")
                || uri.equals("/api/v1/auth/forgot-password")
                || uri.equals("/api/v1/auth/reset-password")
                || uri.equals("/api/v1/auth/resend-verification")
                || uri.equals("/api/v1/auth/verify-email")
        );
    }
}
