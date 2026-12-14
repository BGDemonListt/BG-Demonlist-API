package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.request.RecordSubmissionRequest;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PublicUserResponse;
import com.bgdl.bgdl.models.response.RecordSubmissionResponse;
import com.bgdl.bgdl.security.filter.JwtAuthenticationFilter;
import com.bgdl.bgdl.services.RecordSubmissionService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/records")
@RequiredArgsConstructor
public class RecordSubmissionController {
    private final RecordSubmissionService recordSubmissionService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<PageResponse<RecordSubmissionResponse>> getAll(
            @RequestParam(required = false) RecordSubmissionStatus status,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(recordSubmissionService.getPage(status, search, page, size));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<PageResponse<RecordSubmissionResponse>> getOwn(HttpServletRequest httpRequest,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        PublicUserResponse user = (PublicUserResponse) httpRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        return ResponseEntity.ok(recordSubmissionService.getOwn(user.getId(), page, size));
    }

    @PostMapping
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<RecordSubmissionResponse> create(
            @Validated(RecordSubmissionRequest.Creation.class) @RequestBody RecordSubmissionRequest request,
            HttpServletRequest httpRequest) {
        PublicUserResponse user = (PublicUserResponse) httpRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        return ResponseEntity.ok(recordSubmissionService.createForUser(user.getId(), request));
    }

    @PostMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "moderation_rate_limiter")
    public ResponseEntity<RecordSubmissionResponse> createAccepted(
            @Validated(RecordSubmissionRequest.AdminCreation.class) @RequestBody RecordSubmissionRequest request) {
        return ResponseEntity.ok(recordSubmissionService.createAccepted(request));
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "moderation_rate_limiter")
    public ResponseEntity<RecordSubmissionResponse> update(
            @Validated(RecordSubmissionRequest.Moderation.class) @RequestBody RecordSubmissionRequest recordSubmissionRequest) {
        return ResponseEntity.ok(recordSubmissionService.update(recordSubmissionRequest));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @RateLimiter(name = "moderation_rate_limiter")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        recordSubmissionService.delete(id);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
