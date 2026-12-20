package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record DiscordRoleRule(@Positive @Digits(integer = 10, fraction = 8) BigDecimal minPoints,
                              @Positive Integer maxRank, boolean topDemon) {
}
