package com.bgdl.bgdl.models.request;

import jakarta.validation.constraints.NotNull;

public record ThumbnailOverrideToggleRequest(@NotNull Boolean enabled) {
}
