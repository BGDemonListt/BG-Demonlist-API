package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import java.util.UUID;

public record RecordOrderRequest(
        @NotNull @PositiveOrZero Long revision,
        @NotNull List<@NotNull UUID> recordIds
) {
}
