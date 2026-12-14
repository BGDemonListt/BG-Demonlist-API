package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BadgeRequest(
        @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Z][A-Z0-9_]*") String code,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 10000) String description,
        @Size(max = 255) String iconPath,
        @Pattern(regexp = "#[0-9a-fA-F]{6}") String color
) {
}
