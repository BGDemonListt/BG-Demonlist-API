package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.BulgarianRegion;
import com.bgdl.bgdl.exceptions.player.PlayerNotFoundException;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.request.PlayerCreateRequest;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PlayerDetailsResponse;
import com.bgdl.bgdl.models.response.PlayerLookupResponse;
import com.bgdl.bgdl.models.response.PlayerSummaryResponse;
import com.bgdl.bgdl.models.response.RegionResponse;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.services.BadgeService;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.utils.Pagination;
import com.bgdl.bgdl.utils.ResponseMapper;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PlayerServiceImpl implements PlayerService {
    private static final int PLAYERS_PAGE_SIZE = 15;

    private final PlayerRepository playerRepository;
    private final UserRepository userRepository;
    private final RecordSubmissionRepository recordSubmissionRepository;
    private final BadgeService badgeService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PlayerLookupResponse> lookup(String name, boolean unownedOnly, int page, int size) {
        var players = playerRepository.findLookupPage(name.trim(), unownedOnly,
                Pagination.of(page, size, Sort.by("name").and(Sort.by("id"))));
        Set<UUID> ids = players.stream().map(Player::getId).collect(Collectors.toSet());
        Set<UUID> owned = ids.isEmpty() ? Set.of() : userRepository.findOwnedPlayerIds(ids);
        return PageResponse.from(players, player -> new PlayerLookupResponse(player.getId(), player.getName(),
                toRegionResponse(player.getRegion()), player.getPoints(), player.getRank(), owned.contains(player.getId())));
    }

    @Override
    @Transactional
    public void createPlayer(User user) {
        if (user.getPlayer() != null) {
            return;
        }

        Player player = Player.builder()
                .name(user.getName())
                .points(0.0)
                .completedDemons(new LinkedHashSet<>())
                .build();

        Player savedPlayer = playerRepository.save(player);
        user.setPlayer(savedPlayer);
        userRepository.save(user);
    }

    @Override
    @Transactional
    public PlayerSummaryResponse createUnownedPlayer(PlayerCreateRequest request) {
        Player player = Player.builder()
                .name(request.getName().trim())
                .region(request.getRegion())
                .points(0.0)
                .completedDemons(new LinkedHashSet<>())
                .build();
        return ResponseMapper.playerSummary(playerRepository.save(player));
    }

    @Override
    @Transactional(readOnly = true)
    public Player getById(UUID id) {
        return playerRepository.findByDeletedAtIsNullAndId(id)
                .orElseThrow(PlayerNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PlayerSummaryResponse> getPlayers(String nameFilter, BulgarianRegion regionFilter, int page) {
        int sanitizedPage = Math.max(page, 1);
        Pageable pageable = PageRequest.of(sanitizedPage - 1, PLAYERS_PAGE_SIZE);
        Page<Player> playersPage = playerRepository.findLeaderboardPage(
                nameFilter == null ? "" : nameFilter.trim(),
                regionFilter,
                pageable
        );

        List<PlayerSummaryResponse> summaries = playersPage.stream().map(ResponseMapper::playerSummary).toList();
        badgeService.enrich(summaries);
        return PageResponse.<PlayerSummaryResponse>builder()
                .content(summaries)
                .page(sanitizedPage)
                .size(playersPage.getSize())
                .totalElements(playersPage.getTotalElements())
                .totalPages(playersPage.getTotalPages())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PlayerDetailsResponse getPlayerDetails(UUID id) {
        Player player = playerRepository.findDetailedById(id)
                .orElseThrow(PlayerNotFoundException::new);

        PlayerDetailsResponse response = new PlayerDetailsResponse();
        response.setId(player.getId());
        response.setName(player.getName());
        response.setRegion(toRegionResponse(player.getRegion()));
        response.setPoints(player.getPoints());
        response.setPosition(player.getRank());
        response.setHardestDemon(ResponseMapper.demonSummary(player.getHardestDemon()));
        response.setCreatedAt(player.getCreatedAt());
        response.setFirstVictorsCount(recordSubmissionRepository.countFirstVictors(id));
        PlayerSummaryResponse summary = ResponseMapper.playerSummary(player);
        badgeService.enrich(List.of(summary));
        response.setBadges(summary.getBadges());
        response.setCompletedDemons(
                player.getCompletedDemons().stream()
                        .filter(demon -> demon.getDeletedAt() == null)
                        .sorted(Comparator.comparingInt(Demon::getPosition))
                        .map(ResponseMapper::demonSummary)
                        .toList()
        );
        return response;
    }

    @Override
    public List<RegionResponse> getAvailableRegions() {
        return BulgarianRegion.orderedValues()
                .stream()
                .map(RegionResponse::from)
                .toList();
    }

    private RegionResponse toRegionResponse(BulgarianRegion region) {
        if (region == null) {
            return null;
        }

        return RegionResponse.from(region);
    }
}
