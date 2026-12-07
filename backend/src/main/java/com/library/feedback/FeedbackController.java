package com.library.feedback;

import com.library.common.api.ApiResponse;
import com.library.feedback.FeedbackDtos.Comment;
import com.library.feedback.FeedbackDtos.CommentRequest;
import com.library.feedback.FeedbackDtos.RatingRequest;
import com.library.feedback.FeedbackDtos.ReaderRating;
import com.library.feedback.FeedbackDtos.ReportRequest;
import com.library.feedback.FeedbackDtos.ThreadPage;
import com.library.security.LibraryUserPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1")
public class FeedbackController {

    private final FeedbackService service;

    public FeedbackController(FeedbackService service) {
        this.service = service;
    }

    @GetMapping("/books/{bookId}/feedback")
    public ResponseEntity<ApiResponse<ThreadPage>> list(
        @PathVariable UUID bookId, @RequestParam(required = false) UUID chapterId,
        @RequestParam(defaultValue = "1") int page
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(bookId, chapterId, page));
    }

    @GetMapping("/books/{bookId}/feedback/comments/{commentId}/replies")
    public ResponseEntity<ApiResponse<List<Comment>>> replies(
        @PathVariable UUID bookId, @RequestParam(required = false) UUID chapterId, @PathVariable UUID commentId,
        @RequestParam(defaultValue = "1") int page
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.replies(bookId, chapterId, commentId, page));
    }

    @GetMapping("/account/feedback/{bookId}/rating")
    @PreAuthorize("hasRole('READER')")
    public ResponseEntity<ApiResponse<ReaderRating>> getRating(
        @AuthenticationPrincipal LibraryUserPrincipal reader, @PathVariable UUID bookId,
        @RequestParam(required = false) UUID chapterId
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(service.getRating(reader.getId(), bookId, chapterId)));
    }

    @PutMapping("/account/feedback/{bookId}/rating")
    @PreAuthorize("hasRole('READER')")
    public ResponseEntity<ApiResponse<ReaderRating>> rate(
        @AuthenticationPrincipal LibraryUserPrincipal reader, @PathVariable UUID bookId,
        @RequestParam(required = false) UUID chapterId, @Valid @RequestBody RatingRequest request
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(service.rate(reader.getId(), bookId, chapterId, request.score().intValueExact())));
    }

    @PostMapping("/account/feedback/{bookId}/comments")
    @PreAuthorize("hasRole('READER')")
    public ResponseEntity<ApiResponse<Comment>> comment(
        @AuthenticationPrincipal LibraryUserPrincipal reader, @PathVariable UUID bookId,
        @RequestParam(required = false) UUID chapterId, @Valid @RequestBody CommentRequest request
    ) {
        Comment comment = service.comment(reader.getId(), bookId, chapterId, request.parentId(), request.body());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(ApiResponse.of(comment));
    }

    @PutMapping("/account/feedback/{bookId}/comments/{commentId}/report")
    @PreAuthorize("hasRole('READER')")
    public ResponseEntity<Void> report(
        @AuthenticationPrincipal LibraryUserPrincipal reader, @PathVariable UUID bookId, @PathVariable UUID commentId,
        @RequestParam(required = false) UUID chapterId, @Valid @RequestBody ReportRequest request
    ) {
        service.report(reader.getId(), bookId, chapterId, commentId, request.reason());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
