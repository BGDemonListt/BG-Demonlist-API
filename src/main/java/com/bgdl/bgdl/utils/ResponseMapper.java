package com.bgdl.bgdl.utils;

import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.SkillsetTag;
import com.bgdl.bgdl.models.response.DemonSummaryResponse;
import com.bgdl.bgdl.models.response.PlayerSummaryResponse;
import com.bgdl.bgdl.models.response.RegionResponse;
import com.bgdl.bgdl.models.response.SkillsetTagResponse;
import java.util.Comparator;

public final class ResponseMapper {
    private ResponseMapper() {
    }

    public static DemonSummaryResponse demonSummary(Demon demon) {
        if (demon == null || demon.getDeletedAt() != null) {
            return null;
        }
        DemonSummaryResponse response = new DemonSummaryResponse();
        response.setId(demon.getId());
        response.setLevelId(demon.getLevelId());
        response.setName(demon.getLevelTitle());
        response.setPosition(demon.getPosition());
        response.setPoints(demon.getPoints());
        response.setCreator(demon.getCreatorName());
        response.setYoutubeUrl(demon.getYoutubeUrl());
        response.setOverrideThumbnail(demon.getOverrideThumbnail());
        response.setOverrideThumbnailEnabled(demon.isOverrideThumbnailEnabled());
        response.setSkillsetTags(demon.getSkillsetTags().stream()
                .filter(tag -> tag.getDeletedAt() == null)
                .sorted(Comparator.comparing(SkillsetTag::getName, String.CASE_INSENSITIVE_ORDER))
                .map(tag -> {
                    SkillsetTagResponse item = new SkillsetTagResponse();
                    item.setId(tag.getId());
                    item.setName(tag.getName());
                    return item;
                }).toList());
        return response;
    }

    public static PlayerSummaryResponse playerSummary(Player player) {
        PlayerSummaryResponse response = new PlayerSummaryResponse();
        response.setId(player.getId());
        response.setName(player.getName());
        response.setPoints(player.getPoints());
        response.setPosition(player.getRank());
        response.setRegion(player.getRegion() == null ? null : RegionResponse.from(player.getRegion()));
        return response;
    }
}
