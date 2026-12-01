package com.library.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Validates Origin (and Referer fallback) on unsafe API requests against configured APP_ORIGIN.
 * Registered exclusively inside SecurityFilterChain (not annotated @Component to avoid double execution).
 */
public class OriginCheckFilter extends OncePerRequestFilter {

    private static final Set<String> UNSAFE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final String allowedOrigin;
    private final JsonSecurityHandlers errorWriter;

    public OriginCheckFilter(String allowedOrigin, JsonSecurityHandlers errorWriter) {
        this.allowedOrigin = normalizeOrigin(allowedOrigin);
        this.errorWriter = errorWriter;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        if (UNSAFE_METHODS.contains(request.getMethod()) && request.getRequestURI().startsWith("/api/v1/")) {
            String origin = request.getHeader(HttpHeaders.ORIGIN);
            if (origin != null && !origin.isBlank()) {
                if (!matchesAllowedOrigin(origin)) {
                    reject(response);
                    return;
                }
            } else {
                String referer = request.getHeader(HttpHeaders.REFERER);
                if (referer != null && !referer.isBlank()) {
                    String refererOrigin = extractOrigin(referer);
                    if (refererOrigin == null || !refererOrigin.equals(allowedOrigin)) {
                        reject(response);
                        return;
                    }
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean matchesAllowedOrigin(String rawOrigin) {
        String normalized = normalizeOrigin(rawOrigin);
        return !allowedOrigin.isEmpty() && normalized.equals(allowedOrigin);
    }

    private static String normalizeOrigin(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String extracted = extractOrigin(raw.trim());
        return extracted != null ? extracted : raw.trim().replaceAll("/+$", "").toLowerCase(Locale.ROOT);
    }

    private static String extractOrigin(String url) {
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return null;
            }
            int port = uri.getPort();
            String lowerScheme = scheme.toLowerCase(Locale.ROOT);
            String lowerHost = host.toLowerCase(Locale.ROOT);
            boolean defaultPort = (lowerScheme.equals("http") && port == 80)
                || (lowerScheme.equals("https") && port == 443)
                || port == -1;
            return defaultPort
                ? lowerScheme + "://" + lowerHost
                : lowerScheme + "://" + lowerHost + ":" + port;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private void reject(HttpServletResponse response) throws IOException {
        errorWriter.writeError(
            response,
            HttpStatus.FORBIDDEN,
            "CSRF_INVALID",
            "Origin yêu cầu không được phép."
        );
    }
}
