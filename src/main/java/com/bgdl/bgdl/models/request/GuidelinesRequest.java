package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GuidelinesRequest(
        @NotBlank @Size(max = 100000) String markdownBg,
        @NotBlank @Size(max = 100000) String markdownEn
) {
}
