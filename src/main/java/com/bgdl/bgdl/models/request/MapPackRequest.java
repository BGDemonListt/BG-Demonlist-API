package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record MapPackRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @Pattern(regexp = "^#[0-9a-fA-F]{6}$") String color,
        @NotNull @Size(min = MapPackRequest.MIN_LEVELS, max = MapPackRequest.MAX_LEVELS) List<@NotNull UUID> demonIds
) {
    public static final int MIN_LEVELS = 3;
    public static final int MAX_LEVELS = 20;
}
