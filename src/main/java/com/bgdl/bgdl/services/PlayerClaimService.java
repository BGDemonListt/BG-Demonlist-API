package com.bgdl.bgdl.services;

import com.bgdl.bgdl.enums.PlayerClaimStatus;
import com.bgdl.bgdl.models.response.CurrentPlayerClaimResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PlayerClaimRequestResponse;
import java.util.List;
import java.util.UUID;

public interface PlayerClaimService {
    PageResponse<PlayerClaimRequestResponse> getPage(
            PlayerClaimStatus status, String search, UUID requesterId, int page, int size);

    PlayerClaimRequestResponse requestClaim(UUID requesterId, UUID playerId);
    CurrentPlayerClaimResponse getCurrent(UUID requesterId);
    List<PlayerClaimRequestResponse> getRequests();
    PlayerClaimRequestResponse decide(UUID requestId, UUID adminId, boolean accept);
}
