package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.models.request.GuidelinesRequest;
import com.bgdl.bgdl.models.response.GuidelinesResponse;
import com.bgdl.bgdl.services.GuidelinesService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/guidelines")
@RequiredArgsConstructor
@RateLimiter(name = "general_api_rate_limiter")
public class GuidelinesController {
    private final GuidelinesService guidelinesService;

    @GetMapping
    public ResponseEntity<GuidelinesResponse> get() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(guidelinesService.get());
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<GuidelinesResponse> update(@Valid @RequestBody GuidelinesRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(guidelinesService.update(request));
    }
}
