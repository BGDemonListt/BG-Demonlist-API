package com.bgdl.bgdl.services;

import com.bgdl.bgdl.models.request.GuidelinesRequest;
import com.bgdl.bgdl.models.response.GuidelinesResponse;

public interface GuidelinesService {
    GuidelinesResponse get();
    GuidelinesResponse update(GuidelinesRequest request);
}
