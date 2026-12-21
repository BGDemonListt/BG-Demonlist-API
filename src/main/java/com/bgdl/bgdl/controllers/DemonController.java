package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.enums.DemonSort;
import com.bgdl.bgdl.enums.TagMatch;
import com.bgdl.bgdl.models.request.DemonRequest;
import com.bgdl.bgdl.models.request.RecordOrderRequest;
import com.bgdl.bgdl.models.request.ThumbnailOverrideToggleRequest;
import com.bgdl.bgdl.models.response.DemonOptionResponse;
import com.bgdl.bgdl.models.response.DemonRecordsResponse;
import com.bgdl.bgdl.models.response.DemonResponse;
import com.bgdl.bgdl.models.response.DemonSummaryResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.RecordOrderResponse;
import com.bgdl.bgdl.services.DemonService;
import com.bgdl.bgdl.services.RecordSubmissionService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/demons")
@RequiredArgsConstructor
public class DemonController {
    private final DemonService demonService;
    private final RecordSubmissionService recordSubmissionService;

    @GetMapping
    public ResponseEntity<PageResponse<DemonSummaryResponse>> getAll(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "") String name,
            @RequestParam(required = false) Set<UUID> tagIds,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer minPosition,
            @RequestParam(required = false) Integer maxPosition,
            @RequestParam(defaultValue = "POSITION") DemonSort sort,
            @RequestParam(defaultValue = "ANY") TagMatch tagMatch
    ) {
        PageResponse<DemonSummaryResponse> demons = demonService.getAllDemons(
                name, tagIds, page, size, minPosition, maxPosition, sort, tagMatch);
        return ResponseEntity.ok(demons);
    }

    @GetMapping("/options")
    public ResponseEntity<List<DemonOptionResponse>> getOptions(
            @RequestParam(required = false) Integer minPosition,
            @RequestParam(required = false) Integer maxPosition) {
        return ResponseEntity.ok(demonService.getOptions(minPosition, maxPosition));
    }

    @GetMapping("/{levelId}/records")
    public ResponseEntity<DemonRecordsResponse> getRecords(@PathVariable long levelId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(recordSubmissionService.getPublicRecords(levelId, page, size));
    }

    @GetMapping("/{levelId}/records/order")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RecordOrderResponse> getRecordOrder(@PathVariable long levelId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "100") int size) {
        return ResponseEntity.ok(recordSubmissionService.getOrder(levelId, page, size));
    }

    @PutMapping("/{levelId}/records/order")
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "moderation_rate_limiter")
    public ResponseEntity<Long> replaceRecordOrder(@PathVariable long levelId,
            @Valid @RequestBody RecordOrderRequest request) {
        return ResponseEntity.ok(recordSubmissionService.replaceOrder(levelId, request));
    }

    @GetMapping("/{levelId}")
    public ResponseEntity<DemonResponse> getByLevelId(@PathVariable long levelId) {
        DemonResponse demon = demonService.getDemonByLevelId(levelId);
        return ResponseEntity.ok(demon);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<DemonResponse> create(@Valid @RequestBody DemonRequest demonRequest) {
        DemonResponse demon = demonService.createDemon(demonRequest);
        return ResponseEntity.ok(demon);
    }

    @PutMapping("/{levelId}")
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<DemonResponse> update(
            @PathVariable long levelId,
            @Valid @RequestBody DemonRequest demonRequest) {
        DemonResponse demon = demonService.update(levelId, demonRequest);
        return ResponseEntity.ok(demon);
    }

    @PatchMapping("/{levelId}/thumbnail")
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<DemonResponse> toggleThumbnail(
            @PathVariable long levelId, @Valid @RequestBody ThumbnailOverrideToggleRequest request) {
        return ResponseEntity.ok(demonService.setThumbnailOverrideEnabled(levelId, request.enabled()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        demonService.delete(id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
