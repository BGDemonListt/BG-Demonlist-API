package com.bgdl.bgdl.models.response;

import java.util.UUID;

public record PlayerLookupResponse(
        UUID id, String name, RegionResponse region, Double points, Integer position, boolean owned
) {
}
