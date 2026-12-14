package com.bgdl.bgdl.models.response;

import com.bgdl.bgdl.enums.BadgeRule;
import com.bgdl.bgdl.models.entity.Badge;
import java.util.UUID;

public record BadgeResponse(
        UUID id, String code, String name, String description, String iconPath, String color, BadgeRule rule
) {
    public static BadgeResponse from(Badge badge) {
        return new BadgeResponse(badge.getId(), badge.getCode(), badge.getName(), badge.getDescription(),
                badge.getIconPath(), badge.getColor(), badge.getRule());
    }
}
