package com.bgdl.bgdl.models.response;

import java.util.List;
import java.util.UUID;
import lombok.Data;

@Data
public class PlayerSummaryResponse {
    private UUID id;
    private String name;
    private Double points;
    private Integer position;
    private RegionResponse region;
    private List<BadgeResponse> badges = List.of();
}
