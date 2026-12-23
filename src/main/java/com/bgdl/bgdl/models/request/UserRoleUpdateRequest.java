package com.bgdl.bgdl.models.request;

import com.bgdl.bgdl.enums.Role;
import jakarta.validation.constraints.NotNull;

/** Requested role for an account whose admin membership is changing. */
public record UserRoleUpdateRequest(@NotNull Role role) {
}
