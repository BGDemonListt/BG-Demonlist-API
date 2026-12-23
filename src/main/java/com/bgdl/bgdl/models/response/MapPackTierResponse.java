package com.bgdl.bgdl.models.response;

import java.util.UUID;

public record MapPackTierResponse(Summary tier, long packCount) {
    public record Summary(UUID id, String name, String color, int position) {
    }
}
