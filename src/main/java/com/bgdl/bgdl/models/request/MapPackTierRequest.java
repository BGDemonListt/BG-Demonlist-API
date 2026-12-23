package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MapPackTierRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @Pattern(regexp = "^#[0-9a-fA-F]{6}$") String color
) {
}
