package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.models.request.BadgeRequest;
import com.bgdl.bgdl.models.response.BadgeResponse;
import com.bgdl.bgdl.services.BadgeService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/badges")
@RequiredArgsConstructor
@RateLimiter(name = "general_api_rate_limiter")
public class BadgeController {
    private final BadgeService badgeService;

    @GetMapping
    public ResponseEntity<List<BadgeResponse>> getAll() {
        return ResponseEntity.ok(badgeService.getAll());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<BadgeResponse> create(@Valid @RequestBody BadgeRequest request) {
        return ResponseEntity.status(201).body(badgeService.save(null, request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<BadgeResponse> update(@PathVariable UUID id, @Valid @RequestBody BadgeRequest request) {
        return ResponseEntity.ok(badgeService.save(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        badgeService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/players/{playerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> award(@PathVariable UUID id, @PathVariable UUID playerId) {
        badgeService.award(playerId, id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}/players/{playerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> revoke(@PathVariable UUID id, @PathVariable UUID playerId) {
        badgeService.revoke(playerId, id);
        return ResponseEntity.noContent().build();
    }
}
