package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.models.entity.Guidelines;
import com.bgdl.bgdl.models.request.GuidelinesRequest;
import com.bgdl.bgdl.models.response.GuidelinesResponse;
import com.bgdl.bgdl.repositories.GuidelinesRepository;
import com.bgdl.bgdl.services.GuidelinesService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GuidelinesServiceImpl implements GuidelinesService {
    private static final UUID GUIDELINES_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final GuidelinesRepository guidelinesRepository;

    @Override
    @Transactional(readOnly = true)
    public GuidelinesResponse get() {
        return toResponse(findGuidelines());
    }

    @Override
    @Transactional
    public GuidelinesResponse update(GuidelinesRequest request) {
        Guidelines guidelines = findGuidelines();
        guidelines.setMarkdownBg(request.markdownBg());
        guidelines.setMarkdownEn(request.markdownEn());
        return toResponse(guidelinesRepository.saveAndFlush(guidelines));
    }

    private Guidelines findGuidelines() {
        return guidelinesRepository.findByIdAndDeletedAtIsNull(GUIDELINES_ID)
                .orElseThrow(() -> new NoSuchElementException("Guidelines not found."));
    }

    private GuidelinesResponse toResponse(Guidelines guidelines) {
        return new GuidelinesResponse(guidelines.getMarkdownBg(), guidelines.getMarkdownEn(), guidelines.getUpdatedAt());
    }
}
