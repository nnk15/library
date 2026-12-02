package com.library.admin;

import com.library.account.AccountDtos.ChangePasswordRequest;
import com.library.account.AccountDtos.UpdateProfileRequest;
import com.library.account.AccountService;
import com.library.admin.AdminDtos.AdminDashboardDto;
import com.library.admin.AdminDtos.AdminReaderDto;
import com.library.admin.AdminDtos.UpdateReaderStatusRequest;
import com.library.auth.AuthDtos.UserDto;
import com.library.common.api.ApiResponse;
import com.library.security.ClientIpResolver;
import com.library.security.LibraryUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminManagementController {

    private final AdminService adminService;
    private final AccountService accountService;
    private final ClientIpResolver clientIpResolver;

    public AdminManagementController(
        AdminService adminService,
        AccountService accountService,
        ClientIpResolver clientIpResolver
    ) {
        this.adminService = adminService;
        this.accountService = accountService;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<AdminDashboardDto>> dashboard() {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(adminService.getDashboardStats()));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<AdminReaderDto>>> listReaders(
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(name = "status", required = false) String status,
        @RequestParam(name = "page", defaultValue = "1") int page,
        @RequestParam(name = "pageSize", defaultValue = "12") int pageSize
    ) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(adminService.listReaders(q, status, page, pageSize));
    }

    @PatchMapping("/users/{id}/status")
    public ResponseEntity<ApiResponse<AdminReaderDto>> updateReaderStatus(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @PathVariable("id") UUID id,
        @Valid @RequestBody UpdateReaderStatusRequest request
    ) {
        AdminReaderDto updated = adminService.updateReaderStatus(principal.getId(), id, request.status());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(updated));
    }

    @PatchMapping("/profile")
    public ResponseEntity<ApiResponse<UserDto>> updateAdminProfile(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @Valid @RequestBody UpdateProfileRequest request
    ) {
        UserDto updated = accountService.updateDisplayName(principal.getId(), request.displayName());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(updated));
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changeAdminPassword(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @Valid @RequestBody ChangePasswordRequest request,
        HttpServletRequest httpRequest
    ) {
        accountService.changePassword(principal.getId(), request, clientIpResolver.resolve(httpRequest));
        SecurityContextHolder.clearContext();
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // Already invalidated
            }
        }
        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }
}
