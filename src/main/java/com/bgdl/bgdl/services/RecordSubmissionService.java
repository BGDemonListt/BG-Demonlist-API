package com.bgdl.bgdl.services;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.request.RecordOrderRequest;
import com.bgdl.bgdl.models.request.RecordSubmissionRequest;
import com.bgdl.bgdl.models.response.DemonRecordsResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.RecordOrderResponse;
import com.bgdl.bgdl.models.response.RecordSubmissionResponse;
import java.util.List;
import java.util.UUID;

public interface RecordSubmissionService {
    DemonRecordsResponse getPublicRecords(long levelId, int page, int size);

    RecordOrderResponse getOrder(long levelId, int page, int size);

    long replaceOrder(long levelId, RecordOrderRequest request);

    PageResponse<RecordSubmissionResponse> getOwn(UUID userId, int page, int size);

    PageResponse<RecordSubmissionResponse> getPage(RecordSubmissionStatus status, String search, int page, int size);
    RecordSubmissionResponse createForUser(UUID userId, RecordSubmissionRequest request);

    List<RecordSubmissionResponse> getAll();

    RecordSubmissionResponse create(RecordSubmissionRequest recordSubmissionRequest);

    RecordSubmissionResponse createAccepted(RecordSubmissionRequest recordSubmissionRequest);

    RecordSubmissionResponse update(RecordSubmissionRequest recordSubmissionRequest);

    void delete(UUID id);
}
