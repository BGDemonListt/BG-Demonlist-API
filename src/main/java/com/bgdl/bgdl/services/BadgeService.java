package com.bgdl.bgdl.services;

import com.bgdl.bgdl.models.request.BadgeRequest;
import com.bgdl.bgdl.models.response.BadgeResponse;
import com.bgdl.bgdl.models.response.PlayerSummaryResponse;
import java.util.List;
import java.util.UUID;

public interface BadgeService {
    List<BadgeResponse> getAll();
    BadgeResponse save(UUID id, BadgeRequest request);
    void delete(UUID id);
    void award(UUID playerId, UUID badgeId);
    void revoke(UUID playerId, UUID badgeId);
    void enrich(List<PlayerSummaryResponse> players);
}
