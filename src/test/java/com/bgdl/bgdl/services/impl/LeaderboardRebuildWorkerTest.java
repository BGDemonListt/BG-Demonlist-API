package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.dto.LeaderboardCompletion;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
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
    private LeaderboardDatabaseLock databaseLock;

    @InjectMocks
    private LeaderboardRebuildWorker leaderboardRebuildWorker;

    @Test
    void rebuildLeaderboardRecomputesCompletedDemonsPointsHardestAndRanks() {
        Player firstPlayer = player("Alpha");
        Player secondPlayer = player("Beta");
        Player emptyPlayer = player("Gamma");

        Demon topDemon = demon("Top", 1, 323.0);
        Demon midDemon = demon("Mid", 2, 150.0);
        var alphaTop = new LeaderboardCompletion(firstPlayer.getId(), topDemon, 100);
        var alphaDuplicate = new LeaderboardCompletion(firstPlayer.getId(), topDemon, 95);
        var betaMid = new LeaderboardCompletion(secondPlayer.getId(), midDemon, 100);
        AtomicBoolean completionsClosed = new AtomicBoolean();

        when(playerRepository.findAllByDeletedAtIsNullAndIdIn(anySet()))
                .thenReturn(List.of(firstPlayer, secondPlayer, emptyPlayer));
        when(playerRepository.findAllByDeletedAtIsNullAndPointsGreaterThan(0.0))
                .thenAnswer(invocation -> List.of(firstPlayer, secondPlayer));
        when(recordSubmissionRepository.streamLeaderboardCompletions(anySet()))
                .thenReturn(Stream.of(alphaDuplicate, alphaTop, betaMid).onClose(() -> completionsClosed.set(true)));

        leaderboardRebuildWorker.rebuildAffected(Set.of(), Set.of(
                firstPlayer.getId(), secondPlayer.getId(), emptyPlayer.getId()
        ));

        assertEquals(323.0, firstPlayer.getPoints());
        assertEquals(1, firstPlayer.getRank());
        assertEquals("Top", firstPlayer.getHardestDemon().getLevelTitle());
        assertEquals(1, firstPlayer.getCompletedDemons().size());
        assertTrue(firstPlayer.isBeatTopDemon());

        assertEquals(150.0, secondPlayer.getPoints());
        assertEquals(2, secondPlayer.getRank());
        assertEquals("Mid", secondPlayer.getHardestDemon().getLevelTitle());
        assertFalse(secondPlayer.isBeatTopDemon());

        assertEquals(0.0, emptyPlayer.getPoints());
        assertNull(emptyPlayer.getRank());
        assertNull(emptyPlayer.getHardestDemon());
        assertEquals(0, emptyPlayer.getCompletedDemons().size());
        assertTrue(completionsClosed.get());

        verify(playerRepository, org.mockito.Mockito.times(2)).saveAll(anyList());
    }

    @Test
    void promotionToNumberOneOnlyAwardsFullCompletionsAndClearsTheFormerVictor() {
        Player formerVictor = player("Former Victor");
        formerVictor.setBeatTopDemon(true);
        Player partialVictor = player("Partial Victor");
        Player newVictor = player("New Victor");
        Demon formerTop = demon("Former Top", 2, 200.0);
        Demon newTop = demon("New Top", 1, 323.0);
        var former = new LeaderboardCompletion(formerVictor.getId(), formerTop, 100);
        var partial = new LeaderboardCompletion(partialVictor.getId(), newTop, 95);
        var full = new LeaderboardCompletion(newVictor.getId(), newTop, 100);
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
                .thenReturn(Stream.of(new LeaderboardCompletion(newcomer.getId(), middle, 100)));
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

    private Player player(String name) {
        Player player = new Player();
        player.setId(UUID.randomUUID());
        player.setName(name);
        player.setPoints(0.0);
        player.setCompletedDemons(new LinkedHashSet<>());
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
