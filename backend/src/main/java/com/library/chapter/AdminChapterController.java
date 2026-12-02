package com.library.chapter;

import com.library.chapter.ChapterDtos.AdminChapterDetailDto;
import com.library.chapter.ChapterDtos.AdminChapterSummaryDto;
import com.library.chapter.ChapterDtos.ChapterStatusChangeDto;
import com.library.chapter.ChapterDtos.CreateChapterRequest;
import com.library.chapter.ChapterDtos.ReorderChapterRequest;
import com.library.chapter.ChapterDtos.UpdateChapterRequest;
import com.library.chapter.ChapterDtos.UpdateChapterStatusRequest;
import com.library.common.api.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/admin/books/{bookId}/chapters")
@PreAuthorize("hasRole('ADMIN')")
public class AdminChapterController {

    private final ChapterService chapterService;

    public AdminChapterController(ChapterService chapterService) {
        this.chapterService = chapterService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AdminChapterSummaryDto>>> listChapters(
        @PathVariable("bookId") UUID bookId
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(chapterService.listAdminChapters(bookId)));
    }

    @GetMapping("/{chapterId}")
    public ResponseEntity<ApiResponse<AdminChapterDetailDto>> getChapter(
        @PathVariable("bookId") UUID bookId,
        @PathVariable("chapterId") UUID chapterId
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(chapterService.getAdminChapter(bookId, chapterId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminChapterDetailDto>> createChapter(
        @PathVariable("bookId") UUID bookId,
        @Valid @RequestBody CreateChapterRequest request
    ) {
        AdminChapterDetailDto created = chapterService.createChapter(bookId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(created));
    }

    @PatchMapping("/{chapterId}")
    public ResponseEntity<ApiResponse<AdminChapterDetailDto>> updateChapter(
        @PathVariable("bookId") UUID bookId,
        @PathVariable("chapterId") UUID chapterId,
        @Valid @RequestBody UpdateChapterRequest request
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(chapterService.updateChapter(bookId, chapterId, request)));
    }

    @PatchMapping("/{chapterId}/status")
    public ResponseEntity<ApiResponse<ChapterStatusChangeDto>> updateChapterStatus(
        @PathVariable("bookId") UUID bookId,
        @PathVariable("chapterId") UUID chapterId,
        @Valid @RequestBody UpdateChapterStatusRequest request
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(chapterService.updateChapterStatus(bookId, chapterId, request)));
    }

    @DeleteMapping("/{chapterId}")
    public ResponseEntity<Void> deleteChapter(
        @PathVariable("bookId") UUID bookId,
        @PathVariable("chapterId") UUID chapterId
    ) {
        chapterService.deleteChapter(bookId, chapterId);
        return ResponseEntity.noContent()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .build();
    }

    @PostMapping("/{chapterId}/reorder")
    public ResponseEntity<ApiResponse<List<AdminChapterSummaryDto>>> reorderChapter(
        @PathVariable("bookId") UUID bookId,
        @PathVariable("chapterId") UUID chapterId,
        @Valid @RequestBody ReorderChapterRequest request
    ) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .body(ApiResponse.of(chapterService.reorderChapter(bookId, chapterId, request)));
    }
}
