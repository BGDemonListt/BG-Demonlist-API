package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.enums.Role;
import com.bgdl.bgdl.models.request.ProfileUpdateRequest;
import com.bgdl.bgdl.models.request.UserRoleUpdateRequest;
import com.bgdl.bgdl.models.response.AdminUserResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PublicUserResponse;
import com.bgdl.bgdl.security.filter.JwtAuthenticationFilter;
import com.bgdl.bgdl.services.UserService;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserService userService;

    @DeleteMapping("/{id}/player")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> unlinkPlayer(@PathVariable UUID id) {
        userService.unlinkPlayerFromUser(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/player/{playerId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> assignPlayer(@PathVariable UUID id, @PathVariable UUID playerId) {
        userService.assignPlayerToUser(id, playerId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PageResponse<AdminUserResponse>> getAllUsers(
            @RequestParam(defaultValue = "") String search, @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(userService.getPage(search, role, enabled, page, size));
    }

    @GetMapping("/{id}/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminUserResponse> getByIdAdmin(@PathVariable UUID id) {
        return ResponseEntity.ok(userService.getByIdAdmin(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('USER')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<AdminUserResponse> update(@PathVariable("id") UUID id, @RequestBody AdminUserResponse userDTO, HttpServletRequest httpServletRequest) {
        PublicUserResponse user = (PublicUserResponse) httpServletRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        return ResponseEntity.ok(userService.updateUser(id, userDTO, user));
    }

    /** Changes regular admin membership. */
    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<Void> updateRole(
            @PathVariable UUID id,
            @Valid @RequestBody UserRoleUpdateRequest request,
            HttpServletRequest httpServletRequest) {
        PublicUserResponse user = (PublicUserResponse) httpServletRequest
                .getAttribute(JwtAuthenticationFilter.USER_KEY);
        userService.updateRole(id, request.role(), user);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/profile")
    @PreAuthorize("hasRole('ADMIN') or hasRole('USER')")
    @RateLimiter(name = "general_api_rate_limiter")
    public ResponseEntity<PublicUserResponse> updateProfile(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ProfileUpdateRequest request,
            HttpServletRequest httpServletRequest
    ) {
        PublicUserResponse user = (PublicUserResponse) httpServletRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        return ResponseEntity.ok(userService.updateProfile(id, request, user));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteUser(@PathVariable("id") UUID id, HttpServletRequest httpServletRequest) {
        PublicUserResponse user = (PublicUserResponse) httpServletRequest.getAttribute(JwtAuthenticationFilter.USER_KEY);
        userService.deleteUserById(id, user);
        return ResponseEntity.ok().build();
    }
}
