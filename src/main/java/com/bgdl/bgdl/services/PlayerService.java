package com.bgdl.bgdl.services;

import com.bgdl.bgdl.enums.BulgarianRegion;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.request.PlayerCreateRequest;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PlayerDetailsResponse;
import com.bgdl.bgdl.models.response.PlayerLookupResponse;
import com.bgdl.bgdl.models.response.PlayerSummaryResponse;
import com.bgdl.bgdl.models.response.RegionResponse;
import java.util.List;
import java.util.UUID;

public interface PlayerService {
    PageResponse<PlayerLookupResponse> lookup(
            String name, boolean unownedOnly, int page, int size);

    void createPlayer(User user);
    PlayerSummaryResponse createUnownedPlayer(PlayerCreateRequest request);
    Player getById(UUID id);
    PageResponse<PlayerSummaryResponse> getPlayers(String nameFilter, BulgarianRegion regionFilter, int page);
    PlayerDetailsResponse getPlayerDetails(UUID id);
    List<RegionResponse> getAvailableRegions();
}
