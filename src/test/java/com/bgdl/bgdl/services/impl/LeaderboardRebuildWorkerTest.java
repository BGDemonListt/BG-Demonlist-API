package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.dto.LeaderboardCompletion;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.repositories.PlayerCompletionRepository;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderboardRebuildWorkerTest {

    @Mock
    private PlayerRepository playerRepository;

    @Mock
    private RecordSubmissionRepository recordSubmissionRepository;

    @Mock
    private PlayerCompletionRepository playerCompletionRepository;

    @Mock
    private LeaderboardDatabaseLock databaseLock;

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private LeaderboardRebuildWorker leaderboardRebuildWorker;

    @Test
    void rebuildLeaderboardRecomputesCompletedDemonsPointsHardestAndRanks() {
        Player firstPlayer = player("Alpha");
        Player secondPlayer = player("Beta");
        Player emptyPlayer = player("Gamma");

        Demon topDemon = demon("Top", 1, 323.0);
        Demon midDemon = demon("Mid", 2, 150.0);
        var alphaTop = completion(firstPlayer, topDemon, 100, 60.0);
        var betaMid = completion(secondPlayer, midDemon, 100, 0.0);
        AtomicBoolean completionsClosed = new AtomicBoolean();

        when(playerRepository.findAllByDeletedAtIsNullAndIdIn(anySet()))
                .thenReturn(List.of(firstPlayer, secondPlayer, emptyPlayer));
        when(playerRepository.findAllByDeletedAtIsNullAndPointsGreaterThan(0.0))
                .thenAnswer(invocation -> List.of(firstPlayer, secondPlayer));
        when(recordSubmissionRepository.streamLeaderboardCompletions(anySet()))
                .thenReturn(Stream.of(alphaTop, betaMid).onClose(() -> completionsClosed.set(true)));

        leaderboardRebuildWorker.rebuildAffected(Set.of(), Set.of(
                firstPlayer.getId(), secondPlayer.getId(), emptyPlayer.getId()
        ));

        assertEquals(383.0, firstPlayer.getPoints());
        assertEquals(1, firstPlayer.getRank());
        assertEquals("Top", firstPlayer.getHardestDemon().getLevelTitle());
        assertTrue(firstPlayer.isBeatTopDemon());

        assertEquals(150.0, secondPlayer.getPoints());
        assertEquals(2, secondPlayer.getRank());
        assertEquals("Mid", secondPlayer.getHardestDemon().getLevelTitle());
        assertFalse(secondPlayer.isBeatTopDemon());

        assertEquals(0.0, emptyPlayer.getPoints());
        assertNull(emptyPlayer.getRank());
        assertNull(emptyPlayer.getHardestDemon());
        assertTrue(completionsClosed.get());

        verify(playerCompletionRepository).synchronize(Map.of(
                firstPlayer.getId(), List.of(alphaTop),
                secondPlayer.getId(), List.of(betaMid),
                emptyPlayer.getId(), List.of()));
        verify(playerRepository).flush();
        verify(entityManager).clear();
    }

    @Test
    void promotionToNumberOneOnlyAwardsFullCompletionsAndClearsTheFormerVictor() {
        Player formerVictor = player("Former Victor");
        formerVictor.setBeatTopDemon(true);
        Player partialVictor = player("Partial Victor");
        Player newVictor = player("New Victor");
        Demon formerTop = demon("Former Top", 2, 200.0);
        Demon newTop = demon("New Top", 1, 323.0);
        var former = completion(formerVictor, formerTop, 100, 0.0);
        var partial = completion(partialVictor, newTop, 95, 0.0);
        var full = completion(newVictor, newTop, 100, 0.0);
        Set<UUID> demonIds = Set.of(formerTop.getId(), newTop.getId());
        Set<UUID> playerIds = Set.of(formerVictor.getId(), partialVictor.getId(), newVictor.getId());
        List<Player> players = List.of(formerVictor, partialVictor, newVictor);

        when(recordSubmissionRepository.findDistinctHolderIdsByStatusAndDemonIds(RecordSubmissionStatus.ACCEPTED, demonIds))
                .thenReturn(playerIds);
        when(playerRepository.findAllByDeletedAtIsNullAndIdIn(playerIds)).thenReturn(players);
        when(playerRepository.findAllByDeletedAtIsNullAndPointsGreaterThan(0.0)).thenReturn(players);
        when(recordSubmissionRepository.streamLeaderboardCompletions(playerIds))
                .thenReturn(Stream.of(former, partial, full));

        leaderboardRebuildWorker.rebuildAffected(demonIds, Set.of());

        assertFalse(formerVictor.isBeatTopDemon());
        assertFalse(partialVictor.isBeatTopDemon());
        assertTrue(newVictor.isBeatTopDemon());
    }

    @Test
    void acceptedRecordRecomputesOnlyItsHolderButShiftsOtherRanks() {
        Player leader = player("Leader");
        leader.setPoints(323.0);
        leader.setRank(1);
        Demon top = demon("Top", 1, 323.0);
        leader.setHardestDemon(top);

        Player newcomer = player("Newcomer");
        Demon middle = demon("Middle", 2, 200.0);
        var newcomerClear = completion(newcomer, middle, 100, 0.0);
        Player lower = player("Lower");
        lower.setPoints(100.0);
        lower.setRank(2);
        lower.setHardestDemon(demon("Low", 3, 100.0));

        when(recordSubmissionRepository.findDistinctHolderIdsByStatusAndDemonIds(
                RecordSubmissionStatus.ACCEPTED, Set.of(middle.getId())))
                .thenReturn(Set.of(newcomer.getId()));
        when(playerRepository.findAllByDeletedAtIsNullAndIdIn(Set.of(newcomer.getId())))
                .thenReturn(List.of(newcomer));
        when(recordSubmissionRepository.streamLeaderboardCompletions(Set.of(newcomer.getId())))
                .thenReturn(Stream.of(newcomerClear));
        when(playerRepository.findAllByDeletedAtIsNullAndPointsGreaterThan(0.0))
                .thenReturn(List.of(lower, newcomer, leader));

        leaderboardRebuildWorker.rebuildAffected(Set.of(middle.getId()), Set.of());

        assertEquals(323.0, leader.getPoints());
        assertEquals(1, leader.getRank());
        assertEquals(200.0, newcomer.getPoints());
        assertEquals(2, newcomer.getRank());
        assertEquals(100.0, lower.getPoints());
        assertEquals(3, lower.getRank());
    }

    private LeaderboardCompletion completion(Player player, Demon demon, int progress, double bonus) {
        when(entityManager.getReference(Demon.class, demon.getId())).thenReturn(demon);
        return new LeaderboardCompletion(player.getId(), demon.getId(), demon.getPosition(), demon.getPoints(),
                progress, bonus);
    }

    private Player player(String name) {
        Player player = new Player();
        player.setId(UUID.randomUUID());
        player.setName(name);
        player.setPoints(0.0);
        return player;
    }

    private Demon demon(String title, int position, double points) {
        Demon demon = new Demon();
        demon.setId(UUID.randomUUID());
        demon.setLevelTitle(title);
        demon.setLevelId(position * 1000L);
        demon.setPosition(position);
        demon.setPoints(points);
        return demon;
    }
}
