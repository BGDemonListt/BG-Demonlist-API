package com.bgdl.bgdl.models.dto;

import com.bgdl.bgdl.models.entity.Demon;
import java.util.UUID;

public record LeaderboardCompletion(UUID holderId, Demon demon, int progress) {
}
