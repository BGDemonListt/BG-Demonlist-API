package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.exceptions.player.PlayerNotFoundException;
import com.bgdl.bgdl.models.request.MapPackBonusPreviewRequest;
import com.bgdl.bgdl.models.request.MapPackRequest;
import com.bgdl.bgdl.models.response.MapPackResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.repositories.MapPackRepository;
import com.bgdl.bgdl.services.LeaderboardService;
import com.bgdl.bgdl.services.MapPackService;
import com.bgdl.bgdl.utils.Pagination;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MapPackServiceImpl implements MapPackService {
    private final MapPackRepository repository;
    private final MapPackTierService tierService;
    private final LeaderboardDatabaseLock databaseLock;
    private final LeaderboardService leaderboardService;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<MapPackResponse.Summary> getPacks(String name, UUID tierId, int page, int size) {
        return PageResponse.from(repository.findPage(name.strip(), tierId, Pagination.of(page, size, Sort.unsorted())),
                Function.identity());
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MapPackResponse getPack(UUID id) {
        var pack = repository.findSummary(id).orElseThrow(this::packNotFound);
        return new MapPackResponse(pack, repository.findLevels(id));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<MapPackResponse.Progress> getProgress(UUID playerId, int page, int size) {
        checkPlayer(playerId);
        return PageResponse.from(repository.findProgress(playerId, Pagination.of(page, size, Sort.unsorted())),
                Function.identity());
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MapPackResponse.BonusPreview previewBonus(MapPackBonusPreviewRequest request) {
        UUID playerId = request.playerId();
        if (playerId != null) {
            checkPlayer(playerId);
        }
        if (request.addedDemonIds().stream().anyMatch(request.removedDemonIds()::contains)) {
            throw new BadRequestException("A level cannot be both added and removed.");
        }

        double current = playerId == null ? 0 : repository.previewBonus(playerId, Set.of(), Set.of());
        double projected = request.addedDemonIds().isEmpty() && request.removedDemonIds().isEmpty()
                ? current : repository.previewBonus(playerId, request.addedDemonIds(), request.removedDemonIds());
        return new MapPackResponse.BonusPreview(current, projected);
    }

    @Override
    @Transactional
    public MapPackResponse create(MapPackRequest request) {
        databaseLock.lock();
        tierService.requireTier(request.tierId());
        Set<UUID> levels = validateLevels(request);
        UUID id = UUID.randomUUID();
        repository.insert(id, request);
        repository.replaceLevels(id, request.demonIds());
        leaderboardService.requestRebuild(levels, Set.of());
        return getPack(id);
    }

    @Override
    @Transactional
    public MapPackResponse update(UUID id, MapPackRequest request) {
        databaseLock.lock();
        tierService.requireTier(request.tierId());
        Set<UUID> levels = validateLevels(request);
        if (!repository.update(id, request)) {
            throw packNotFound();
        }
        var previousLevels = repository.findLevelIds(id);
        if (!previousLevels.equals(request.demonIds())) {
            repository.replaceLevels(id, request.demonIds());
            Set<UUID> previous = Set.copyOf(previousLevels);
            if (!previous.equals(levels)) {
                Set<UUID> affected = new HashSet<>(previous);
                affected.addAll(levels);
                leaderboardService.requestRebuild(affected, Set.of());
            }
        }
        return getPack(id);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        databaseLock.lock();
        Set<UUID> previousLevels = Set.copyOf(repository.findLevelIds(id));
        if (!repository.delete(id)) {
            throw packNotFound();
        }
        leaderboardService.requestRebuild(previousLevels, Set.of());
    }

    private Set<UUID> validateLevels(MapPackRequest request) {
        int levelCount = request.demonIds().size();
        if (levelCount < MapPackRequest.MIN_LEVELS || levelCount > MapPackRequest.MAX_LEVELS) {
            throw new BadRequestException("A map pack must contain between 3 and 20 levels.");
        }
        Set<UUID> levels = Set.copyOf(request.demonIds());
        if (levels.size() != levelCount) {
            throw new BadRequestException("A map pack must contain distinct levels.");
        }
        if (repository.countActiveLevels(levels) != levels.size()) {
            throw new BadRequestException("A map pack can only contain active levels.");
        }
        return levels;
    }

    private void checkPlayer(UUID playerId) {
        if (!repository.activePlayerExists(playerId)) {
            throw new PlayerNotFoundException();
        }
    }

    private NoSuchElementException packNotFound() {
        return new NoSuchElementException("Map pack not found.");
    }
}
