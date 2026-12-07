package com.library.auth;

import com.library.user.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record CsrfTokenDto(
        String token,
        String headerName,
        String parameterName
    ) {
    }

    public record RegisterRequest(
        @NotBlank(message = "Tên hiển thị không được để trống.")
        @Size(max = 100, message = "Tên hiển thị tối đa 100 ký tự.")
        String displayName,

        @NotBlank(message = "Email không được để trống.")
        @Email(message = "Email không đúng định dạng.")
        @Size(max = 254, message = "Email tối đa 254 ký tự.")
        String email,

        @NotBlank(message = "Mật khẩu không được để trống.")
        @Size(min = 8, max = 128, message = "Mật khẩu phải từ 8 đến 128 ký tự.")
        String password
    ) {
    }

    public record LoginRequest(
        @NotBlank(message = "Email không được để trống.")
        @Email(message = "Email không đúng định dạng.")
        @Size(max = 254, message = "Email tối đa 254 ký tự.")
        String email,

        @NotBlank(message = "Mật khẩu không được để trống.")
        @Size(min = 1, max = 128, message = "Mật khẩu không hợp lệ.")
        String password
    ) {
    }

    public record EmailRequest(
        @NotBlank(message = "Email không được để trống.")
        @Email(message = "Email không đúng định dạng.")
        @Size(max = 254, message = "Email tối đa 254 ký tự.")
        String email
    ) {}

    public record EmailTokenRequest(
        @NotBlank(message = "Thiếu mã xác minh.")
        @Pattern(regexp = "[A-Za-z0-9_-]{43}", message = "Mã xác minh không hợp lệ.")
        String token,
        @Size(max = 128, message = "Mật khẩu tối đa 128 ký tự.")
        String password
    ) {}

    public record ResetPasswordRequest(
        @NotBlank(message = "Thiếu mã đặt lại mật khẩu.")
        @Pattern(regexp = "[A-Za-z0-9_-]{43}", message = "Mã đặt lại mật khẩu không hợp lệ.")
        String token,
        @NotBlank(message = "Mật khẩu không được để trống.")
        @Size(min = 8, max = 128, message = "Mật khẩu phải từ 8 đến 128 ký tự.")
        String password
    ) {}

    public record GoogleStartRequest(
        @NotBlank @Pattern(regexp = "login|link") String mode,
        @Size(max = 2048) String next
    ) {}

    public record GoogleStartDto(String authorizationUrl) {}

    public record AuthOptions(boolean emailEnabled, boolean googleEnabled) {}

    public record RegistrationAccepted(boolean emailVerificationRequired) {}

    public record EmailRequestAccepted(boolean accepted) {}

    public record UserDto(
        UUID id,
        String email,
        String displayName,
        String role,
        String status,
        Instant createdAt,
        boolean emailVerified,
        boolean googleLinked
    ) {
        public static UserDto from(User user) {
            return new UserDto(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole().getDbValue(),
                user.getStatus().getDbValue(),
                user.getCreatedAt(),
                user.isEmailVerified(),
                user.getGoogleSubject() != null
            );
        }
    }
}
