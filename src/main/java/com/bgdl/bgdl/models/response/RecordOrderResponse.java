package com.bgdl.bgdl.models.response;

import java.util.UUID;

public record RecordOrderResponse(long revision, PageResponse<Entry> records) {
    public record Entry(UUID id, String playerName, int progress) {
    }
}
