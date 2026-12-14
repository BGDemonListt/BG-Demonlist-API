package com.bgdl.bgdl.models.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record PublicRecordResponse(
        UUID id, int progress, String youtubeUrl, LocalDateTime createdAt, PlayerSummaryResponse holder
) {
}
