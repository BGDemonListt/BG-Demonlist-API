package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.enums.PlayerClaimStatus;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.models.request.PlayerClaimDecisionRequest;
import com.bgdl.bgdl.models.request.PlayerClaimRequestCreate;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PlayerClaimRequestResponse;
import com.bgdl.bgdl.models.response.PublicUserResponse;
import com.bgdl.bgdl.security.filter.JwtAuthenticationFilter;
import com.bgdl.bgdl.services.PlayerClaimService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/player-claims")
@RequiredArgsConstructor
public class PlayerClaimController {
    private final PlayerClaimService playerClaimService;

    @PostMapping
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<PlayerClaimRequestResponse> requestClaim(
            @Valid @RequestBody PlayerClaimRequestCreate request,
            HttpServletRequest httpRequest
    ) {
        PublicUserResponse user = (PublicUserResponse) httpRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(playerClaimService.requestClaim(user.getId(), request.getPlayerId()));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PageResponse<PlayerClaimRequestResponse>> getRequests(
            @RequestParam(required = false) PlayerClaimStatus status,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(playerClaimService.getPage(status, search, null, page, size));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
    public ResponseEntity<PageResponse<PlayerClaimRequestResponse>> getOwn(HttpServletRequest httpRequest,
            @RequestParam(required = false) PlayerClaimStatus status,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        PublicUserResponse user = (PublicUserResponse) httpRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        return ResponseEntity.ok(playerClaimService.getPage(status, "", user.getId(), page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PlayerClaimRequestResponse> decide(
            @PathVariable UUID id,
            @Valid @RequestBody PlayerClaimDecisionRequest request,
            HttpServletRequest httpRequest
    ) {
        PublicUserResponse admin = (PublicUserResponse) httpRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        if (request.getStatus() != PlayerClaimStatus.ACCEPTED
                && request.getStatus() != PlayerClaimStatus.REJECTED) {
            throw new BadRequestException("Decision status must be ACCEPTED or REJECTED.");
        }
        return ResponseEntity.ok(playerClaimService.decide(id, admin.getId(),
                request.getStatus() == PlayerClaimStatus.ACCEPTED));
    }
}
