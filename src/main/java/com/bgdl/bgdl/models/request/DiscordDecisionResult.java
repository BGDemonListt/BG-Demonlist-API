package com.bgdl.bgdl.models.request;

import com.bgdl.bgdl.enums.DiscordDecisionOutcome;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record DiscordDecisionResult(@NotNull UUID leaseId, @NotNull DiscordDecisionOutcome outcome) {
}
