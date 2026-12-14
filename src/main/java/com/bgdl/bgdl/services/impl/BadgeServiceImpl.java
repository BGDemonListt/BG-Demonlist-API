package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.BadgeRule;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.exceptions.player.PlayerNotFoundException;
import com.bgdl.bgdl.models.entity.Badge;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.request.BadgeRequest;
import com.bgdl.bgdl.models.response.BadgeResponse;
import com.bgdl.bgdl.models.response.PlayerSummaryResponse;
import com.bgdl.bgdl.repositories.BadgeRepository;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import com.bgdl.bgdl.services.BadgeService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BadgeServiceImpl implements BadgeService {
    private final BadgeRepository badgeRepository;
    private final PlayerRepository playerRepository;
    private final RecordSubmissionRepository recordRepository;

    @Override
    @Transactional(readOnly = true)
    public List<BadgeResponse> getAll() {
        return badgeRepository.findAllByDeletedAtIsNullOrderByCodeAsc().stream().map(BadgeResponse::from).toList();
    }

    @Override
    @Transactional
    public BadgeResponse save(UUID id, BadgeRequest request) {
        Badge badge = id == null ? new Badge() : findBadge(id);
        badgeRepository.findByCodeAndDeletedAtIsNull(request.code()).filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new BadRequestException("Badge code is already in use.");
                });
        if (badge.getRule() != BadgeRule.MANUAL && !request.code().equals(badge.getCode())) {
            throw new BadRequestException("Automatic badge codes cannot be changed.");
        }
        badge.setCode(request.code());
        badge.setName(request.name().trim());
        badge.setDescription(request.description());
        badge.setIconPath(request.iconPath());
        badge.setColor(request.color());
        return BadgeResponse.from(badgeRepository.save(badge));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        Badge badge = findBadge(id);
        badge.delete();
        badgeRepository.save(badge);
    }

    @Override
    @Transactional
    public void award(UUID playerId, UUID badgeId) {
        Player player = findPlayerForUpdate(playerId);
        Badge badge = findManualBadge(badgeId);
        player.getBadges().add(badge);
        playerRepository.save(player);
    }

    @Override
    @Transactional
    public void revoke(UUID playerId, UUID badgeId) {
        Player player = findPlayerForUpdate(playerId);
        findManualBadge(badgeId);
        player.getBadges().removeIf(badge -> badge.getId().equals(badgeId));
        playerRepository.save(player);
    }

    @Override
    @Transactional(readOnly = true)
    public void enrich(List<PlayerSummaryResponse> players) {
        if (players.isEmpty()) {
            return;
        }
        Set<UUID> ids = players.stream().map(PlayerSummaryResponse::getId).collect(Collectors.toSet());
        Map<UUID, List<BadgeResponse>> awards = new HashMap<>();
        badgeRepository.findAwards(ids).forEach(award -> awards.computeIfAbsent(award.getPlayerId(),
                key -> new ArrayList<>()).add(BadgeResponse.from(award.getBadge())));
        Map<UUID, RecordSubmissionRepository.BadgeEligibility> eligibility = recordRepository.findBadgeEligibility(ids)
                .stream().collect(Collectors.toMap(RecordSubmissionRepository.BadgeEligibility::getPlayerId, row -> row));
        Set<UUID> topPlayers = playerRepository.findTopPlayerIds(ids);
        List<Badge> definitions = badgeRepository.findAllByDeletedAtIsNullOrderByCodeAsc();
        for (UUID id : ids) {
            var completion = eligibility.get(id);
            for (Badge badge : definitions) {
                boolean earned = switch (badge.getRule()) {
                    case MANUAL -> false;
                    case TOP_PLAYER -> topPlayers.contains(id);
                    case TOP_DEMON -> completion != null && completion.getTopDemon() > 0;
                    case TEN_MAIN_LIST -> completion != null && completion.getMainCompletions() >= 10;
                };
                if (earned) {
                    awards.computeIfAbsent(id, key -> new ArrayList<>()).add(BadgeResponse.from(badge));
                }
            }
        }
        players.forEach(player -> player.setBadges(awards.getOrDefault(player.getId(), List.of()).stream()
                .sorted(Comparator.comparing(BadgeResponse::code)).toList()));
    }

    private Badge findBadge(UUID id) {
        return badgeRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new NoSuchElementException("Badge not found."));
    }

    private Badge findManualBadge(UUID id) {
        Badge badge = findBadge(id);
        if (badge.getRule() != BadgeRule.MANUAL) {
            throw new BadRequestException("Automatic badges are computed from current standings and completions.");
        }
        return badge;
    }

    private Player findPlayerForUpdate(UUID id) {
        return playerRepository.findActiveByIdForUpdate(id).orElseThrow(PlayerNotFoundException::new);
    }
}
