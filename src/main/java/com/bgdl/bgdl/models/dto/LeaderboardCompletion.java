package com.bgdl.bgdl.models.dto;

import java.util.UUID;

public record LeaderboardCompletion(
        UUID holderId, UUID demonId, int position, double points, int progress, double packBonusPoints
) {
    public static final String RESULT_MAPPING = "leaderboardCompletion";
}
