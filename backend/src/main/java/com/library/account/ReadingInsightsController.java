package com.library.account;

import com.library.common.api.ApiResponse;
import com.library.security.LibraryUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/account/insights")
@PreAuthorize("hasRole('READER')")
public class ReadingInsightsController {
    private final ReadingInsightsService service;

    public ReadingInsightsController(ReadingInsightsService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<ReadingInsightsService.Insights>> get(
        @AuthenticationPrincipal LibraryUserPrincipal principal
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.of(service.get(principal.getId())));
    }

    @PutMapping("/goal")
    public ResponseEntity<ApiResponse<ReadingInsightsService.Insights>> goal(
        @AuthenticationPrincipal LibraryUserPrincipal principal, @Valid @RequestBody GoalRequest request
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.of(service.setGoal(principal.getId(), request.target())));
    }

    public record GoalRequest(@Min(1) @Max(10000) int target) {}
}
