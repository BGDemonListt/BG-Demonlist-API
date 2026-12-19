package com.bgdl.bgdl.models.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record EventResponse(
        UUID id, String titleBg, String titleEn, String descriptionBg, String descriptionEn,
        UUID demonId, UUID badgeId, String bannerImage, String badgeImage,
        LocalDateTime startedAt, LocalDateTime endsAt, boolean active
) {
}
