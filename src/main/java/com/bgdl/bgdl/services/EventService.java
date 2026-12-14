package com.bgdl.bgdl.services;

import com.bgdl.bgdl.models.request.EventRequest;
import com.bgdl.bgdl.models.response.EventResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import java.util.UUID;

public interface EventService {
    PageResponse<EventResponse> getPage(Boolean active, String search, int page, int size);
    EventResponse getPublic(UUID id);
    EventResponse save(UUID id, EventRequest request);
    void delete(UUID id);
}
