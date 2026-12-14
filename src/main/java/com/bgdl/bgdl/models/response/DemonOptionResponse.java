package com.bgdl.bgdl.models.response;

import java.util.UUID;

public record DemonOptionResponse(UUID id, Long levelId, String name, int position) {
}
