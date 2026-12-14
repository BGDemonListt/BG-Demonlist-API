package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.models.response.StatsResponse;
import com.bgdl.bgdl.repositories.DemonRepository;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import com.bgdl.bgdl.services.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {
    private final PlayerRepository playerRepository;
    private final DemonRepository demonRepository;
    private final RecordSubmissionRepository recordRepository;

    @Override
    @Transactional(readOnly = true)
    public StatsResponse getStats() {
        return new StatsResponse(playerRepository.countByDeletedAtIsNull(), demonRepository.countByDeletedAtIsNull(),
                recordRepository.countPublicAccepted(), playerRepository.sumActivePoints());
    }
}
