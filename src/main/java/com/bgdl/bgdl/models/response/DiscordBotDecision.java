package com.bgdl.bgdl.models.response;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import java.time.OffsetDateTime;
import java.util.UUID;

public record DiscordBotDecision(String id, UUID leaseId, String discordId, String levelTitle, int progress,
                                 RecordSubmissionStatus status, OffsetDateTime decidedAt) {
}
