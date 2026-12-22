package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.DemonSort;
import com.bgdl.bgdl.enums.TagMatch;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.exceptions.demon.DemonCreateException;
import com.bgdl.bgdl.exceptions.demon.DemonInMapPacksException;
import com.bgdl.bgdl.exceptions.demon.DemonInvalidPositionException;
import com.bgdl.bgdl.exceptions.demon.DemonNotFoundException;
import com.bgdl.bgdl.exceptions.demon.DemonSkillsetTagLimitExceededException;
import com.bgdl.bgdl.exceptions.skillsettag.SkillsetTagNotFoundException;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.SkillsetTag;
import com.bgdl.bgdl.models.request.DemonRequest;
import com.bgdl.bgdl.models.response.DemonOptionResponse;
import com.bgdl.bgdl.models.response.DemonResponse;
import com.bgdl.bgdl.models.response.DemonSummaryResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.SkillsetTagResponse;
import com.bgdl.bgdl.repositories.DemonRepository;
import com.bgdl.bgdl.repositories.MapPackRepository;
import com.bgdl.bgdl.repositories.SkillsetTagRepository;
import com.bgdl.bgdl.repositories.specification.DemonSpecifications;
import com.bgdl.bgdl.services.DemonService;
import com.bgdl.bgdl.services.LeaderboardService;
import com.bgdl.bgdl.utils.Pagination;
import com.bgdl.bgdl.utils.ResponseMapper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DemonServiceImpl extends BaseService<Demon, UUID> implements DemonService {
    private static final int DEMONS_PAGE_SIZE = 20;

    private final DemonRepository demonRepository;
    private final SkillsetTagRepository skillsetTagRepository;
    private final LeaderboardService leaderboardService;
    private final LeaderboardDatabaseLock databaseLock;
    private final MapPackRepository mapPackRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DemonSummaryResponse> getAllDemons(String nameFilter, Set<UUID> skillsetTagIds, int page) {
        return getAllDemons(nameFilter, skillsetTagIds, Math.max(page, 1), DEMONS_PAGE_SIZE,
                null, null, DemonSort.POSITION, TagMatch.ANY);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DemonSummaryResponse> getAllDemons(String nameFilter, Set<UUID> skillsetTagIds,
            int page, int size, Integer minPosition, Integer maxPosition, DemonSort sort, TagMatch tagMatch) {
        validatePositionRange(minPosition, maxPosition);
        Sort ordering = sort == DemonSort.NEWEST ? Sort.by("createdAt").descending() : Sort.by("position");
        Pageable pageable = Pagination.of(page, size, ordering.and(Sort.by("id")));
        Page<Demon> demonsPage = demonRepository.findAll(
                Specification.allOf(
                        DemonSpecifications.active(),
                        DemonSpecifications.nameContains(nameFilter),
                        DemonSpecifications.positionBetween(minPosition, maxPosition),
                        tagMatch == TagMatch.ALL ? DemonSpecifications.hasAllSkillsetTags(skillsetTagIds)
                                : DemonSpecifications.hasAnySkillsetTag(skillsetTagIds)
                ),
                pageable
        );

        if (!demonsPage.isEmpty()) {
            demonRepository.findAllWithSkillsetTagsByIdIn(
                    demonsPage.stream().map(Demon::getId).collect(Collectors.toSet()));
        }
        return PageResponse.from(demonsPage, ResponseMapper::demonSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DemonOptionResponse> getOptions(Integer minPosition, Integer maxPosition) {
        validatePositionRange(minPosition, maxPosition);
        return demonRepository.findAll(Specification.allOf(DemonSpecifications.active(),
                        DemonSpecifications.positionBetween(minPosition, maxPosition)),
                        Sort.by("position").and(Sort.by("id")))
                .stream().map(d -> new DemonOptionResponse(d.getId(), d.getLevelId(),
                        d.getLevelTitle(), d.getPosition())).toList();
    }

    private void validatePositionRange(Integer min, Integer max) {
        if ((min != null && min < 1) || (max != null && max < 1)
                || (min != null && max != null && min > max)) {
            throw new BadRequestException("Positions must be positive and minPosition must not exceed maxPosition.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Demon getById(UUID id) {
        return getEntityById(id, true);
    }

    @Override
    @Transactional(readOnly = true)
    public DemonResponse getDemonByLevelId(long levelId) {
        return toResponse(getEntityByLevelId(levelId));
    }

    @Override
    @Transactional
    public DemonResponse createDemon(DemonRequest demonRequest) {
        databaseLock.lock();
        if (demonRepository.findByDeletedAtIsNullAndLevelId(demonRequest.getLevelId()).isPresent()) {
            throw new DemonCreateException(true);
        }

        Demon demon = mapRequestToDemon(new Demon(), demonRequest);
        List<Demon> activeDemons = new ArrayList<>(demonRepository.findAllByDeletedAtIsNullOrderByPositionAsc());
        Map<UUID, DemonPlacement> previousPlacements = activeDemons.stream()
                .collect(Collectors.toMap(Demon::getId, current -> new DemonPlacement(current.getPosition(), current.getPoints())));
        List<Demon> reorderedDemons = reorderDemons(activeDemons, demon, demonRequest.getPosition());

        demonRepository.saveAll(reorderedDemons);
        Set<UUID> affectedDemonIds = reorderedDemons.stream()
                .filter(current -> current.getId() != null && previousPlacements.containsKey(current.getId()))
                .filter(current -> !new DemonPlacement(current.getPosition(), current.getPoints())
                        .equals(previousPlacements.get(current.getId())))
                .map(Demon::getId)
                .collect(Collectors.toSet());
        if (!affectedDemonIds.isEmpty()) {
            leaderboardService.requestRebuild(affectedDemonIds, Set.of());
        }
        return toResponse(demon);
    }

    @Override
    @Transactional
    public DemonResponse update(long levelId, DemonRequest demonRequest) {
        databaseLock.lock();
        Demon demon = getEntityByLevelId(levelId);
        List<Demon> activeDemons = new ArrayList<>(demonRepository.findAllByDeletedAtIsNullOrderByPositionAsc());
        Map<UUID, DemonPlacement> previousPlacements = activeDemons.stream()
                .collect(Collectors.toMap(Demon::getId, current -> new DemonPlacement(current.getPosition(), current.getPoints())));
        Optional<Demon> potentialDemon = demonRepository.findByDeletedAtIsNullAndLevelIdAndIdNot(
                demonRequest.getLevelId(),
                demon.getId()
        );

        if (potentialDemon.isPresent()) {
            throw new DemonCreateException(true);
        }

        mapRequestToDemon(demon, demonRequest);
        activeDemons.removeIf(existingDemon -> existingDemon.getId().equals(demon.getId()));

        List<Demon> reorderedDemons = reorderDemons(activeDemons, demon, demonRequest.getPosition());
        demonRepository.saveAll(reorderedDemons);
        Set<UUID> affectedDemonIds = reorderedDemons.stream()
                .filter(current -> !new DemonPlacement(current.getPosition(), current.getPoints())
                        .equals(previousPlacements.get(current.getId())))
                .map(Demon::getId)
                .collect(Collectors.toSet());
        if (!affectedDemonIds.isEmpty()) {
            leaderboardService.requestRebuild(affectedDemonIds, Set.of());
        }
        return toResponse(demon);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        databaseLock.lock();
        Demon demon = getEntityById(id, false);
        List<String> packNames = mapPackRepository.findPackNamesByDemonId(id);
        if (!packNames.isEmpty()) {
            throw new DemonInMapPacksException(packNames);
        }
        Set<UUID> affectedDemonIds = demonRepository.findAllByDeletedAtIsNullOrderByPositionAsc().stream()
                .map(Demon::getId)
                .collect(Collectors.toSet());
        affectedDemonIds.add(id);
        super.delete(id);

        if (demon.getDeletedAt() != null) {
            rebalanceRemainingDemons(id);
        } else {
            List<Demon> activeDemons = new ArrayList<>(demonRepository.findAllByDeletedAtIsNullOrderByPositionAsc());
            activeDemons.removeIf(existingDemon -> existingDemon.getId().equals(demon.getId()));
            List<Demon> reorderedDemons = reorderDemons(activeDemons, demon, demon.getPosition());
            demonRepository.saveAll(reorderedDemons);
        }

        leaderboardService.requestRebuild(affectedDemonIds, Set.of());
    }

    @Override
    @Transactional
    public DemonResponse setThumbnailOverrideEnabled(long levelId, boolean enabled) {
        databaseLock.lock();
        Demon demon = getEntityByLevelId(levelId);
        if (enabled && demon.getOverrideThumbnail() == null) {
            throw new BadRequestException("Set overrideThumbnail before enabling the thumbnail override.");
        }
        demon.setOverrideThumbnailEnabled(enabled);
        return toResponse(demonRepository.save(demon));
    }

    @Override
    protected JpaRepository<Demon, UUID> getRepository() {
        return demonRepository;
    }

    @Override
    protected NoSuchElementException notFoundException() {
        return new DemonNotFoundException();
    }

    private Demon getEntityByLevelId(long levelId) {
        return demonRepository.findByDeletedAtIsNullAndLevelId(levelId)
                .orElseThrow(this::notFoundException);
    }

    private List<Demon> reorderDemons(List<Demon> demons, Demon targetDemon, int requestedPosition) {
        int boundedPosition = normalizePosition(requestedPosition, demons.size() + 1);
        demons.add(boundedPosition - 1, targetDemon);

        for (int index = 0; index < demons.size(); index++) {
            Demon demon = demons.get(index);
            demon.setPosition(index + 1);
            demon.recalculatePoints();
        }

        return demons;
    }

    private void rebalanceRemainingDemons(UUID removedDemonId) {
        List<Demon> activeDemons = new ArrayList<>(demonRepository.findAllByDeletedAtIsNullOrderByPositionAsc());
        activeDemons.removeIf(existingDemon -> existingDemon.getId().equals(removedDemonId));

        for (int index = 0; index < activeDemons.size(); index++) {
            Demon demon = activeDemons.get(index);
            demon.setPosition(index + 1);
            demon.recalculatePoints();
        }

        demonRepository.saveAll(activeDemons);
    }

    private int normalizePosition(int requestedPosition, int maxAllowedPosition) {
        if (requestedPosition < 1 || requestedPosition > maxAllowedPosition) {
            throw new DemonInvalidPositionException();
        }

        return requestedPosition;
    }

    private Demon mapRequestToDemon(Demon demon, DemonRequest request) {
        demon.setLevelTitle(request.getLevelTitle());
        demon.setLevelId(request.getLevelId());
        demon.setCreatorName(request.getCreatorName());
        demon.setCreatorId(request.getCreatorId());
        demon.setDescription(request.getDescription());
        demon.setLevelPassword(request.getLevelPassword());
        demon.setYoutubeUrl(request.getYoutubeUrl());
        demon.setOverrideThumbnail(request.getOverrideThumbnail());
        demon.setOverrideThumbnailEnabled(request.isOverrideThumbnailEnabled());
        demon.setMusicName(request.getMusicName());
        demon.setMusicId(request.getMusicId());
        demon.setMusicCreatorName(request.getMusicCreatorName());
        demon.setMusicUrl(request.getMusicUrl());
        demon.setRequirement(request.getRequirement());
        demon.setDifficulty(request.getDifficulty());
        demon.setLength(request.getLength());
        demon.setDurationLabel(request.getDurationLabel());
        demon.setGameVersion(request.getGameVersion());
        demon.setSkillsetTags(resolveSkillsetTags(request.getSkillsetTagIds()));
        return demon;
    }

    private DemonResponse toResponse(Demon demon) {
        DemonResponse response = new DemonResponse();
        response.setId(demon.getId());
        response.setLevelTitle(demon.getLevelTitle());
        response.setLevelId(demon.getLevelId());
        response.setCreatorName(demon.getCreatorName());
        response.setCreatorId(demon.getCreatorId());
        response.setDescription(demon.getDescription());
        response.setLevelPassword(demon.getLevelPassword());
        response.setYoutubeUrl(demon.getYoutubeUrl());
        response.setOverrideThumbnail(demon.getOverrideThumbnail());
        response.setOverrideThumbnailEnabled(demon.isOverrideThumbnailEnabled());
        response.setMusicName(demon.getMusicName());
        response.setMusicId(demon.getMusicId());
        response.setMusicCreatorName(demon.getMusicCreatorName());
        response.setMusicUrl(demon.getMusicUrl());
        response.setRequirement(demon.getRequirement());
        response.setPosition(demon.getPosition());
        response.setPoints(demon.getPoints());
        response.setDifficulty(demon.getDifficulty());
        response.setLength(demon.getLength());
        response.setDurationLabel(demon.getDurationLabel());
        response.setGameVersion(demon.getGameVersion());
        response.setSkillsetTags(toSkillsetTagResponses(demon.getSkillsetTags()));
        return response;
    }

    private Set<SkillsetTag> resolveSkillsetTags(Set<UUID> skillsetTagIds) {
        if (skillsetTagIds == null || skillsetTagIds.isEmpty()) {
            return new LinkedHashSet<>();
        }

        if (skillsetTagIds.size() > 4) {
            throw new DemonSkillsetTagLimitExceededException();
        }

        List<SkillsetTag> tags = skillsetTagRepository.findAllByDeletedAtIsNullAndIdIn(skillsetTagIds);
        if (tags.size() != skillsetTagIds.size()) {
            throw new SkillsetTagNotFoundException();
        }

        return tags.stream()
                .sorted(Comparator.comparing(SkillsetTag::getName, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<SkillsetTagResponse> toSkillsetTagResponses(Collection<SkillsetTag> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }

        return tags.stream()
                .sorted(Comparator.comparing(SkillsetTag::getName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toSkillsetTagResponse)
                .toList();
    }

    private SkillsetTagResponse toSkillsetTagResponse(SkillsetTag tag) {
        SkillsetTagResponse response = new SkillsetTagResponse();
        response.setId(tag.getId());
        response.setName(tag.getName());
        return response;
    }

    private record DemonPlacement(int position, double points) {
    }
}
