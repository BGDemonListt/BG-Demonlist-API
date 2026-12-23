package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.MapPackTierDirection;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.exceptions.mapPack.MapPackTierInUseException;
import com.bgdl.bgdl.models.request.MapPackTierRequest;
import com.bgdl.bgdl.models.response.MapPackTierResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.repositories.MapPackTierRepository;
import com.bgdl.bgdl.utils.Pagination;
import java.util.UUID;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MapPackTierService {
    private final MapPackTierRepository repository;
    private final LeaderboardDatabaseLock databaseLock;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<MapPackTierResponse> list(String name, int page, int size) {
        return PageResponse.from(repository.findPage(name.strip(), Pagination.of(page, size, Sort.unsorted())),
                Function.identity());
    }

    @Transactional
    public MapPackTierResponse.Summary create(MapPackTierRequest request) {
        databaseLock.lock();
        UUID id = UUID.randomUUID();
        checkName(request, id);
        repository.insert(id, request);
        return requireTier(id);
    }

    @Transactional
    public MapPackTierResponse.Summary update(UUID id, MapPackTierRequest request) {
        databaseLock.lock();
        requireTier(id);
        checkName(request, id);
        repository.update(id, request);
        return requireTier(id);
    }

    @Transactional
    public void move(UUID id, MapPackTierDirection direction) {
        databaseLock.lock();
        repository.move(requireTier(id), direction);
    }

    @Transactional
    public void delete(UUID id, UUID replacementId) {
        databaseLock.lock();
        requireTier(id);
        if (id.equals(replacementId)) {
            throw new BadRequestException("The replacement must be a different tier.");
        }
        if (replacementId != null) {
            requireTier(replacementId);
            repository.reassignPacks(id, replacementId);
        } else if (repository.hasPacks(id)) {
            throw new MapPackTierInUseException();
        }
        repository.delete(id);
    }

    public MapPackTierResponse.Summary requireTier(UUID id) {
        return repository.find(id).orElseThrow(() -> new NoSuchElementException("Map pack tier not found."));
    }

    private void checkName(MapPackTierRequest request, UUID id) {
        if (repository.nameExists(request.name().strip(), id)) {
            throw new BadRequestException("A map pack tier already uses this name.");
        }
    }
}
