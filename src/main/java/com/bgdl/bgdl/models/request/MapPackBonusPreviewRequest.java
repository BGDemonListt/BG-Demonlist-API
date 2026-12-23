package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;

public record MapPackBonusPreviewRequest(
        UUID playerId,
        @NotNull @Size(max = 5000) Set<@NotNull UUID> addedDemonIds,
        @NotNull @Size(max = 5000) Set<@NotNull UUID> removedDemonIds
) {
}
