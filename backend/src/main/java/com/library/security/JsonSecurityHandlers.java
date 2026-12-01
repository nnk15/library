package com.library.security;

import com.library.common.api.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Ensures Spring Security 401/403/CSRF failures always return standardized JSON ApiErrorResponse
 * instead of HTML redirects (Architecture v1.3 §4.6).
 */
@Component
public class JsonSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public JsonSecurityHandlers(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(
        HttpServletRequest request,
        HttpServletResponse response,
        AuthenticationException authException
    ) throws IOException {
        writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Vui lòng đăng nhập để tiếp tục.");
    }

    @Override
    public void handle(
        HttpServletRequest request,
        HttpServletResponse response,
        AccessDeniedException accessDeniedException
    ) throws IOException {
        if (accessDeniedException instanceof CsrfException) {
            writeError(response, HttpStatus.FORBIDDEN, "CSRF_INVALID", "Phiên bảo mật CSRF không hợp lệ hoặc đã hết hạn.");
            return;
        }
        writeError(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền truy cập nội dung này.");
    }

    public void writeError(HttpServletResponse response, HttpStatus status, String code, String message)
        throws IOException {
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        ApiErrorResponse body = ApiErrorResponse.of(code, message, UUID.randomUUID().toString());
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
