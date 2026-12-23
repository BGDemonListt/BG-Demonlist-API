package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record MapPackRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull UUID tierId,
        @NotNull @Size(min = MapPackRequest.MIN_LEVELS, max = MapPackRequest.MAX_LEVELS) List<@NotNull UUID> demonIds
) {
    public static final int MIN_LEVELS = 3;
    public static final int MAX_LEVELS = 20;
}
