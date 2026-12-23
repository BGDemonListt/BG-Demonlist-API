package com.bgdl.bgdl.models.response;

import java.util.List;
import java.util.UUID;

public record MapPackResponse(Summary pack, List<Level> levels) {
    public record Summary(UUID id, String name, MapPackTierResponse.Summary tier, int levelCount, double bonusPoints) {
    }

    public record Level(UUID id, long levelId, String name, int position, double points) {
    }

    public record Progress(Summary pack, int completedLevelCount, double earnedBonusPoints) {
    }

    public record BonusPreview(double currentBonusPoints, double projectedBonusPoints) {
    }
}
