package com.bgdl.bgdl.services;

import com.bgdl.bgdl.models.request.MapPackBonusPreviewRequest;
import com.bgdl.bgdl.models.request.MapPackRequest;
import com.bgdl.bgdl.models.response.MapPackResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import java.util.UUID;

public interface MapPackService {
    PageResponse<MapPackResponse.Summary> getPacks(String name, UUID tierId, int page, int size);

    MapPackResponse getPack(UUID id);

    PageResponse<MapPackResponse.Progress> getProgress(UUID playerId, int page, int size);

    MapPackResponse.BonusPreview previewBonus(MapPackBonusPreviewRequest request);

    MapPackResponse create(MapPackRequest request);

    MapPackResponse update(UUID id, MapPackRequest request);

    void delete(UUID id);
}
