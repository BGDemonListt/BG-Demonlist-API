package com.bgdl.bgdl.models.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class CurrentPlayerClaimResponse {
    private final PlayerDetailsResponse player;
    private final PlayerClaimRequestResponse pendingClaim;
}
