package com.library.book;

import com.library.book.BookDtos.AdminBookDetailDto;
import com.library.book.BookDtos.AdminBookSummaryDto;
import com.library.book.BookDtos.CreateBookRequest;
import com.library.book.BookDtos.UpdateBookCoverUrlRequest;
import com.library.book.BookDtos.UpdateBookRequest;
import com.library.book.BookDtos.UpdateBookStatusRequest;
import com.library.common.api.ApiResponse;
import com.library.security.ClientIpResolver;
import com.library.security.LibraryUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import org.springframework.web.multipart.MultipartFile;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/admin/books")
@PreAuthorize("hasRole('ADMIN')")
public class AdminBookController {

    private final BookService bookService;
    private final ClientIpResolver clientIpResolver;

    public AdminBookController(BookService bookService, ClientIpResolver clientIpResolver) {
        this.bookService = bookService;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AdminBookSummaryDto>>> listBooks(
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(name = "category", required = false) String category,
        @RequestParam(name = "publishStatus", required = false) String publishStatus,
        @RequestParam(name = "readingStatus", required = false) String readingStatus,
        @RequestParam(name = "featured", required = false) Boolean featured,
        @RequestParam(name = "page", defaultValue = "1") int page,
        @RequestParam(name = "pageSize", defaultValue = "12") int pageSize
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(bookService.listAdminBooks(q, category, publishStatus, readingStatus, featured, page, pageSize));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminBookDetailDto>> getBook(@PathVariable("id") UUID id) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(bookService.getAdminBook(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminBookDetailDto>> createBook(
        @Valid @RequestBody CreateBookRequest request
    ) {
        AdminBookDetailDto created = bookService.createBook(request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(created));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminBookDetailDto>> updateBook(
        @PathVariable("id") UUID id,
        @Valid @RequestBody UpdateBookRequest request
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(bookService.updateBook(id, request)));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<AdminBookDetailDto>> updateBookStatus(
        @PathVariable("id") UUID id,
        @Valid @RequestBody UpdateBookStatusRequest request
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(bookService.updatePublishStatus(id, request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBook(@PathVariable("id") UUID id) {
        bookService.deleteBook(id);
        return ResponseEntity.noContent()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .build();
    }

    @PutMapping(value = "/{id}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<AdminBookDetailDto>> uploadBookCover(
        @PathVariable("id") UUID id,
        @RequestParam("file") MultipartFile file,
        @AuthenticationPrincipal LibraryUserPrincipal principal,
        HttpServletRequest httpRequest
    ) {
        String clientIp = clientIpResolver.resolve(httpRequest);
        AdminBookDetailDto updated = bookService.uploadBookCover(id, file, principal.getId(), clientIp);
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(updated));
    }

    @PutMapping(value = "/{id}/cover", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<AdminBookDetailDto>> setBookCoverUrl(
        @PathVariable("id") UUID id,
        @Valid @RequestBody UpdateBookCoverUrlRequest request
    ) {
        AdminBookDetailDto updated = bookService.setBookCoverUrl(id, request);
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(updated));
    }

    @DeleteMapping("/{id}/cover")
    public ResponseEntity<Void> removeBookCover(@PathVariable("id") UUID id) {
        bookService.removeBookCover(id);
        return ResponseEntity.noContent()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .build();
    }
}
