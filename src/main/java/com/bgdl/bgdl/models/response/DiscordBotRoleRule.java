package com.bgdl.bgdl.models.response;

import java.math.BigDecimal;

public record DiscordBotRoleRule(String roleId, BigDecimal minPoints, Integer maxRank, boolean topDemon) {
}
