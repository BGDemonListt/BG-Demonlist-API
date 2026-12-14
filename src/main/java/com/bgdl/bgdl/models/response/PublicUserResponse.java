package com.bgdl.bgdl.models.response;

import com.bgdl.bgdl.enums.Role;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublicUserResponse {
    private UUID id;
    private UUID playerId;
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private RegionResponse region;
    private String name;
    private Double points;
    private String email;
    private Role role;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private DiscordProfileResponse discord;

    public UUID getPlayerId() {
        return playerId;
    }

    public void setPlayerId(UUID playerId) {
        this.playerId = playerId;
    }
}
