package com.library.feedback;

import com.library.common.api.ApiResponse;
import com.library.feedback.FeedbackDtos.ModerationComment;
import com.library.feedback.FeedbackDtos.ModerationReport;
import com.library.feedback.FeedbackDtos.VisibilityRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/admin/feedback/comments")
@PreAuthorize("hasRole('ADMIN')")
public class FeedbackModerationController {

    private final FeedbackModerationService service;

    public FeedbackModerationController(FeedbackModerationService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ModerationComment>>> comments(
        @RequestParam(defaultValue = "reported") String filter, @RequestParam(defaultValue = "1") int page
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.comments(filter, page));
    }

    @GetMapping("/{id}/reports")
    public ResponseEntity<ApiResponse<List<ModerationReport>>> reports(
        @PathVariable UUID id, @RequestParam(defaultValue = "1") int page
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.reports(id, page));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<Void> visibility(@PathVariable UUID id, @Valid @RequestBody VisibilityRequest request) {
        service.setHidden(id, request.hidden());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PutMapping("/{id}/reports/resolve")
    public ResponseEntity<Void> resolveReports(@PathVariable UUID id) {
        service.resolveReports(id);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
