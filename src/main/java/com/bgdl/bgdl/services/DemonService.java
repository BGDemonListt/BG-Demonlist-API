package com.bgdl.bgdl.services;

import com.bgdl.bgdl.enums.DemonSort;
import com.bgdl.bgdl.enums.TagMatch;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.request.DemonRequest;
import com.bgdl.bgdl.models.response.DemonOptionResponse;
import com.bgdl.bgdl.models.response.DemonResponse;
import com.bgdl.bgdl.models.response.DemonSummaryResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface DemonService {
    PageResponse<DemonSummaryResponse> getAllDemons(String nameFilter, Set<UUID> skillsetTagIds, int page);

    PageResponse<DemonSummaryResponse> getAllDemons(String name, Set<UUID> tags, int page, int size,
            Integer minPosition, Integer maxPosition, DemonSort sort, TagMatch tagMatch);

    List<DemonOptionResponse> getOptions(Integer minPosition, Integer maxPosition);

    Demon getById(UUID id);

    DemonResponse getDemonByLevelId(long levelId);

    DemonResponse createDemon(DemonRequest demonRequest);

    DemonResponse update(long levelId, DemonRequest demonRequest);

    DemonResponse setThumbnailOverrideEnabled(long levelId, boolean enabled);

    void delete(UUID id);
}
