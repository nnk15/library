package com.library.auth;

import com.library.auth.AuthDtos.CsrfTokenDto;
import com.library.auth.AuthDtos.LoginRequest;
import com.library.auth.AuthDtos.RegisterRequest;
import com.library.auth.AuthDtos.UserDto;
import com.library.common.api.ApiResponse;
import com.library.security.ClientIpResolver;
import com.library.security.LibraryUserPrincipal;
import com.library.security.SessionValidationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1")
public class AuthController {

    private final AuthService authService;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final ClientIpResolver clientIpResolver;

    public AuthController(
        AuthService authService,
        SessionAuthenticationStrategy sessionAuthenticationStrategy,
        SecurityContextRepository securityContextRepository,
        ClientIpResolver clientIpResolver
    ) {
        this.authService = authService;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping("/auth/csrf")
    public ResponseEntity<ApiResponse<CsrfTokenDto>> csrf(CsrfToken csrfToken) {
        // Calling getToken() materializes the deferred CSRF token and persists it in HttpSession
        CsrfTokenDto dto = new CsrfTokenDto(
            csrfToken.getToken(),
            csrfToken.getHeaderName(),
            csrfToken.getParameterName()
        );
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(dto));
    }

    @PostMapping("/auth/register")
    public ResponseEntity<ApiResponse<UserDto>> register(
        @Valid @RequestBody RegisterRequest request,
        HttpServletRequest httpRequest
    ) {
        UserDto created = authService.register(request, resolveClientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(created));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<ApiResponse<UserDto>> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        return performLogin(request, false, httpRequest, httpResponse);
    }

    @PostMapping("/auth/admin/login")
    public ResponseEntity<ApiResponse<UserDto>> adminLogin(
        @Valid @RequestBody LoginRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        return performLogin(request, true, httpRequest, httpResponse);
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        SecurityContextHolder.clearContext();
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // Session already invalidated
            }
        }
        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @GetMapping("/auth/me")
    public ResponseEntity<ApiResponse<UserDto>> me(@AuthenticationPrincipal LibraryUserPrincipal principal) {
        UserDto user = authService.getCurrentUser(principal.getId());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(user));
    }

    @GetMapping("/account/profile")
    @PreAuthorize("hasRole('READER')")
    public ResponseEntity<ApiResponse<UserDto>> readerProfile(@AuthenticationPrincipal LibraryUserPrincipal principal) {
        UserDto user = authService.getCurrentUser(principal.getId());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(user));
    }

    @GetMapping("/admin/profile")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<UserDto>> adminProfile(@AuthenticationPrincipal LibraryUserPrincipal principal) {
        UserDto user = authService.getCurrentUser(principal.getId());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(user));
    }

    private ResponseEntity<ApiResponse<UserDto>> performLogin(
        LoginRequest request,
        boolean adminOnly,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        Authentication authentication = authService.authenticate(request, adminOnly, resolveClientIp(httpRequest));
        LibraryUserPrincipal principal = (LibraryUserPrincipal) authentication.getPrincipal();

        // Ensure an HttpSession exists before running fixation protection + CSRF rotation
        httpRequest.getSession(true);
        sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.setAttribute(SessionValidationFilter.ATTR_AUTH_CREATED_AT, Instant.now().toEpochMilli());
            session.setAttribute(SessionValidationFilter.ATTR_AUTH_REVISION, principal.getAuthRevision());
        }

        UserDto dto = authService.getCurrentUser(principal.getId());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(dto));
    }

    private String resolveClientIp(HttpServletRequest request) {
        return clientIpResolver.resolve(request);
    }
}
