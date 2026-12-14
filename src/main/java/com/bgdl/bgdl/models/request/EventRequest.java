package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.UUID;

public record EventRequest(
        @NotBlank @Size(max = 200) String titleBg,
        @NotBlank @Size(max = 200) String titleEn,
        @Size(max = 20000) String descriptionBg,
        @Size(max = 20000) String descriptionEn,
        UUID demonId,
        UUID badgeId,
        @NotNull LocalDateTime startedAt,
        @NotNull LocalDateTime endsAt,
        boolean active
) {
}
