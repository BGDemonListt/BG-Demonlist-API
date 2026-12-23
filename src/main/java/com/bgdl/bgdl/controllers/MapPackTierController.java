package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.enums.MapPackTierDirection;
import com.bgdl.bgdl.models.request.MapPackTierRequest;
import com.bgdl.bgdl.models.response.MapPackTierResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.services.impl.MapPackTierService;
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
@RequestMapping("/api/v1/map-pack-tiers")
@RequiredArgsConstructor
@RateLimiter(name = "general_api_rate_limiter")
public class MapPackTierController {
    private final MapPackTierService service;

    @GetMapping
    public PageResponse<MapPackTierResponse> list(@RequestParam(defaultValue = "") String name,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(name, page, size);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public MapPackTierResponse.Summary create(@Valid @RequestBody MapPackTierRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MapPackTierResponse.Summary update(@PathVariable UUID id, @Valid @RequestBody MapPackTierRequest request) {
        return service.update(id, request);
    }

    @PutMapping("/{id}/order")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void move(@PathVariable UUID id, @RequestParam MapPackTierDirection direction) {
        service.move(id, direction);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @RequestParam(required = false) UUID replacementTierId) {
        service.delete(id, replacementTierId);
    }
}
