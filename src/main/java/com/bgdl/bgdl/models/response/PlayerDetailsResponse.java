package com.bgdl.bgdl.models.response;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.Data;

@Data
public class PlayerDetailsResponse {
    private UUID id;
    private String name;
    private RegionResponse region;
    private Double points;
    private Integer position;
    private DemonSummaryResponse hardestDemon;
    private List<DemonSummaryResponse> completedDemons;
    private LocalDateTime createdAt;
    private long firstVictorsCount;
    private List<BadgeResponse> badges = List.of();
}
