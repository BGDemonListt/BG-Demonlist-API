package com.bgdl.bgdl.models.response;

import java.time.LocalDateTime;

public record GuidelinesResponse(String markdownBg, String markdownEn, LocalDateTime updatedAt) {
}
