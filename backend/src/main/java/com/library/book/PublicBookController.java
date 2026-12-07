package com.library.book;

import com.library.book.PublicBookDtos.PublicBookDetailDto;
import com.library.book.PublicBookDtos.PublicBookSummaryDto;
import com.library.book.PublicBookDtos.PublicChapterItemDto;
import com.library.book.PublicBookDtos.PublicChapterReadDto;
import com.library.common.api.ApiResponse;
import com.library.security.ClientIpResolver;
import com.library.security.DatabaseRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/books")
public class PublicBookController {

    private final PublicBookService publicBookService;
    private final ClientIpResolver clientIpResolver;
    private final DatabaseRateLimiter rateLimiter;
    private final PublicCatalogCache cache;

    public PublicBookController(
        PublicBookService publicBookService,
        ClientIpResolver clientIpResolver,
        DatabaseRateLimiter rateLimiter,
        PublicCatalogCache cache
    ) {
        this.publicBookService = publicBookService;
        this.clientIpResolver = clientIpResolver;
        this.rateLimiter = rateLimiter;
        this.cache = cache;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<PublicBookSummaryDto>>> listBooks(
        @RequestParam(name = "q", required = false) String q,
        @RequestParam(name = "category", required = false) String category,
        @RequestParam(name = "sort", defaultValue = "latest") String sort,
        @RequestParam(name = "period", defaultValue = "all") String period,
        @RequestParam(name = "page", defaultValue = "1") int page,
        @RequestParam(name = "pageSize", defaultValue = "12") int pageSize
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(cache.books(q, category, sort, period, page, pageSize,
                () -> publicBookService.listPublicBooks(q, category, sort, period, page, pageSize)));
    }

    @GetMapping("/{bookSlug}")
    public ResponseEntity<ApiResponse<PublicBookDetailDto>> getBook(
        @PathVariable("bookSlug") String bookSlug
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(publicBookService.getPublicBookBySlug(bookSlug)));
    }

    @GetMapping("/{bookSlug}/recommendations")
    public ResponseEntity<ApiResponse<List<PublicBookSummaryDto>>> recommendations(
        @PathVariable("bookSlug") String bookSlug
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(publicBookService.recommendations(bookSlug)));
    }

    @PostMapping("/{bookSlug}/views")
    public ResponseEntity<Void> recordView(
        @PathVariable("bookSlug") String bookSlug,
        HttpServletRequest request
    ) {
        rateLimiter.consumeOrThrow("book_views_ip", clientIpResolver.resolve(request), 120, Duration.ofMinutes(1));
        publicBookService.recordBookView(bookSlug);
        return ResponseEntity.noContent().header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }

    @GetMapping("/{bookSlug}/chapters")
    public ResponseEntity<ApiResponse<List<PublicChapterItemDto>>> listChapters(
        @PathVariable("bookSlug") String bookSlug,
        @RequestParam(name = "page", defaultValue = "1") int page,
        @RequestParam(name = "pageSize", defaultValue = "50") int pageSize
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(publicBookService.listPublicChapters(bookSlug, page, pageSize));
    }

    @GetMapping("/{bookSlug}/chapters/{chapterSlug}")
    public ResponseEntity<ApiResponse<PublicChapterReadDto>> readChapter(
        @PathVariable("bookSlug") String bookSlug,
        @PathVariable("chapterSlug") String chapterSlug
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(publicBookService.getPublicChapter(bookSlug, chapterSlug)));
    }
}
