package com.bgdl.bgdl.models.response;



public record DemonRecordsResponse(
        PageResponse<PublicRecordResponse> records, long totalVictors, PlayerSummaryResponse firstVictor
) {
}
