package com.library.account;

import com.library.account.AccountDtos.BookmarkItemDto;
import com.library.account.AccountDtos.BookmarkStatusDto;
import com.library.account.AccountDtos.ChangePasswordRequest;
import com.library.account.AccountDtos.CreateBookmarkRequest;
import com.library.account.AccountDtos.HistoryItemDto;
import com.library.account.AccountDtos.ResumeReadingDto;
import com.library.account.AccountDtos.UpdateProfileRequest;
import com.library.account.AccountDtos.UpdateShelfRequest;
import com.library.account.AccountDtos.UpsertHistoryRequest;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/account")
@PreAuthorize("hasRole('READER')")
public class AccountController {

    private final AccountService accountService;
    private final ClientIpResolver clientIpResolver;

    public AccountController(AccountService accountService, ClientIpResolver clientIpResolver) {
        this.accountService = accountService;
        this.clientIpResolver = clientIpResolver;
    }

    @PatchMapping("/profile")
    public ResponseEntity<ApiResponse<UserDto>> updateProfile(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @Valid @RequestBody UpdateProfileRequest request
    ) {
        UserDto updated = accountService.updateDisplayName(principal.getId(), request.displayName());
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(updated));
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @Valid @RequestBody ChangePasswordRequest request,
        HttpServletRequest httpRequest
    ) {
        accountService.changePassword(principal.getId(), request, clientIpResolver.resolve(httpRequest));
        invalidateCurrentSession(httpRequest);
        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @GetMapping("/bookmarks")
    public ResponseEntity<ApiResponse<List<BookmarkItemDto>>> listBookmarks(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @RequestParam(name = "page", defaultValue = "1") int page,
        @RequestParam(name = "pageSize", defaultValue = "12") int pageSize,
        @RequestParam(name = "shelf", required = false) String shelf
    ) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(accountService.listBookmarks(principal.getId(), page, pageSize, shelf));
    }

    @PatchMapping("/bookmarks/{bookId}/shelf")
    public ResponseEntity<Void> updateShelf(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @PathVariable UUID bookId,
        @Valid @RequestBody UpdateShelfRequest request
    ) {
        accountService.updateBookmarkShelf(principal.getId(), bookId, request.shelf());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @GetMapping("/bookmarks/{bookId}")
    public ResponseEntity<ApiResponse<BookmarkStatusDto>> getBookmarkStatus(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @PathVariable("bookId") UUID bookId
    ) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(new BookmarkStatusDto(accountService.isBookmarked(principal.getId(), bookId))));
    }

    @PostMapping("/bookmarks")
    public ResponseEntity<ApiResponse<BookmarkItemDto>> addBookmark(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @Valid @RequestBody CreateBookmarkRequest request
    ) {
        AccountService.BookmarkAddResult res = accountService.addBookmark(principal.getId(), request.bookId());
        return ResponseEntity.status(res.created() ? HttpStatus.CREATED : HttpStatus.OK)
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(res.item()));
    }

    @DeleteMapping("/bookmarks/{bookId}")
    public ResponseEntity<Void> removeBookmark(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @PathVariable("bookId") UUID bookId
    ) {
        accountService.removeBookmark(principal.getId(), bookId);
        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<HistoryItemDto>>> listHistory(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @RequestParam(name = "page", defaultValue = "1") int page,
        @RequestParam(name = "pageSize", defaultValue = "12") int pageSize
    ) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(accountService.listHistory(principal.getId(), page, pageSize));
    }

    @PutMapping("/history/{bookId}")
    public ResponseEntity<ApiResponse<HistoryItemDto>> upsertHistory(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @PathVariable("bookId") UUID bookId,
        @Valid @RequestBody UpsertHistoryRequest request,
        HttpServletRequest httpRequest
    ) {
        HistoryItemDto updated = accountService.upsertHistory(
            principal.getId(),
            bookId,
            request.chapterId(),
            clientIpResolver.resolve(httpRequest)
        );
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(updated));
    }

    @DeleteMapping("/history/{bookId}")
    public ResponseEntity<Void> deleteHistory(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @PathVariable("bookId") UUID bookId
    ) {
        accountService.deleteHistory(principal.getId(), bookId);
        return ResponseEntity.noContent()
            .cacheControl(CacheControl.noStore())
            .build();
    }

    @GetMapping("/history/{bookId}/resume")
    public ResponseEntity<ApiResponse<ResumeReadingDto>> resumeReading(
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        @PathVariable("bookId") UUID bookId
    ) {
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(accountService.resolveResume(principal.getId(), bookId)));
    }

    private void invalidateCurrentSession(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // Already invalidated
            }
        }
    }
}
