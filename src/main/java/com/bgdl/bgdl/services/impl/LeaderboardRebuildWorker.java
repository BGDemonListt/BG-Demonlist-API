package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.dto.LeaderboardCompletion;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LeaderboardRebuildWorker {
    private static final int PLAYER_BATCH_SIZE = 128;

    private final PlayerRepository playerRepository;
    private final RecordSubmissionRepository recordSubmissionRepository;
    private final LeaderboardDatabaseLock databaseLock;
    private final EntityManager entityManager;

    @Transactional
    public void rebuildAffected(Set<UUID> demonIds, Set<UUID> playerIds) {
        // Serialize ranking updates across application instances without blocking API reads.
        databaseLock.lock();

        Set<UUID> affectedPlayerIds = new HashSet<>(playerIds);
        if (!demonIds.isEmpty()) {
            affectedPlayerIds.addAll(recordSubmissionRepository.findDistinctHolderIdsByStatusAndDemonIds(
                    RecordSubmissionStatus.ACCEPTED, demonIds
            ));
        }
        if (affectedPlayerIds.isEmpty()) {
            return;
        }

        var affected = affectedPlayerIds.iterator();
        while (affected.hasNext()) {
            Set<UUID> batch = HashSet.newHashSet(PLAYER_BATCH_SIZE);
            while (affected.hasNext() && batch.size() < PLAYER_BATCH_SIZE) {
                batch.add(affected.next());
            }
            rebuildPlayerBatch(batch);
        }
        rebuildRanks();
    }

    private void rebuildPlayerBatch(Set<UUID> playerIds) {
        List<Player> affectedPlayers = playerRepository.findAllByDeletedAtIsNullAndIdIn(playerIds);
        if (affectedPlayers.isEmpty()) {
            return;
        }
        Map<UUID, List<LeaderboardCompletion>> completedByPlayer = new HashMap<>();
        try (var completions = recordSubmissionRepository.streamLeaderboardCompletions(playerIds)) {
            completions.forEach(completion -> completedByPlayer
                    .computeIfAbsent(completion.holderId(), ignored -> new ArrayList<>()).add(completion));
        }

        for (Player player : affectedPlayers) {
            List<LeaderboardCompletion> completed = completedByPlayer.getOrDefault(player.getId(), List.of());
            Set<Demon> demons = new LinkedHashSet<>();
            for (var completion : completed) {
                demons.add(entityManager.getReference(Demon.class, completion.demonId()));
            }
            player.setCompletedDemons(demons);
            player.setHardestDemon(demons.isEmpty() ? null : demons.iterator().next());
            double basePoints = completed.stream().mapToDouble(LeaderboardCompletion::points).sum();
            double bonus = completed.isEmpty() ? 0 : completed.getFirst().packBonusPoints();
            player.setPoints(basePoints + bonus);
            player.setBeatTopDemon(completed.stream().anyMatch(completion ->
                    completion.position() == 1 && completion.progress() == 100));
            if (completed.isEmpty()) {
                player.setRank(null);
            }
        }
        playerRepository.saveAll(affectedPlayers);
        playerRepository.flush();
        entityManager.clear();
    }

    private void rebuildRanks() {
        List<Player> rankedPlayers = new ArrayList<>(playerRepository.findAllByDeletedAtIsNullAndPointsGreaterThan(0.0));
        rankedPlayers.sort(
                Comparator.comparing(Player::getPoints, Comparator.reverseOrder())
                        .thenComparingInt(player -> player.getHardestDemon().getPosition())
                        .thenComparing(Player::getName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Player::getId)
        );

        List<Player> changedRanks = new ArrayList<>();
        for (int index = 0; index < rankedPlayers.size(); index++) {
            Player player = rankedPlayers.get(index);
            if (!Objects.equals(player.getRank(), index + 1)) {
                player.setRank(index + 1);
                changedRanks.add(player);
            }
        }
        playerRepository.saveAll(changedRanks);
    }
}
