package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.models.request.MapPackBonusPreviewRequest;
import com.bgdl.bgdl.models.request.MapPackRequest;
import com.bgdl.bgdl.models.response.MapPackResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.services.MapPackService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@RateLimiter(name = "general_api_rate_limiter")
public class MapPackController {
    private final MapPackService mapPackService;

    @GetMapping("/map-packs")
    public PageResponse<MapPackResponse.Summary> list(
            @RequestParam(defaultValue = "") String name,
            @RequestParam(required = false) UUID tierId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return mapPackService.getPacks(name, tierId, page, size);
    }

    @GetMapping("/map-packs/{id}")
    public MapPackResponse detail(@PathVariable UUID id) {
        return mapPackService.getPack(id);
    }

    @GetMapping("/players/{id}/map-packs")
    public PageResponse<MapPackResponse.Progress> progress(@PathVariable UUID id,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return mapPackService.getProgress(id, page, size);
    }

    @PostMapping("/map-packs/bonus-preview")
    public MapPackResponse.BonusPreview preview(@Valid @RequestBody MapPackBonusPreviewRequest request) {
        return mapPackService.previewBonus(request);
    }

    @PostMapping("/map-packs")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public MapPackResponse create(@Valid @RequestBody MapPackRequest request) {
        return mapPackService.create(request);
    }

    @PutMapping("/map-packs/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MapPackResponse update(@PathVariable UUID id, @Valid @RequestBody MapPackRequest request) {
        return mapPackService.update(id, request);
    }

    @DeleteMapping("/map-packs/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        mapPackService.delete(id);
    }
}
