package com.bgdl.bgdl.repositories;

import com.bgdl.bgdl.models.dto.LeaderboardCompletion;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PlayerCompletionRepository {
    private static final int WRITE_BATCH_SIZE = 256;

    private final NamedParameterJdbcTemplate jdbc;

    public void synchronize(Map<UUID, List<LeaderboardCompletion>> desired) {
        Map<UUID, Set<UUID>> existing = jdbc.query("""
                SELECT player_id, demon_id FROM player_completed_demons WHERE player_id IN (:ids)
                """, Map.of("ids", desired.keySet()), rows -> {
            Map<UUID, Set<UUID>> byPlayer = new HashMap<>();
            while (rows.next()) {
                UUID playerId = rows.getObject("player_id", UUID.class);
                byPlayer.computeIfAbsent(playerId, ignored -> new HashSet<>())
                        .add(rows.getObject("demon_id", UUID.class));
            }
            return byPlayer;
        });

        List<CompletionKey> additions = new ArrayList<>();
        desired.forEach((playerId, completions) -> {
            Set<UUID> stored = existing.get(playerId);
            for (var completion : completions) {
                UUID demonId = completion.demonId();
                if (stored == null || !stored.remove(demonId)) {
                    additions.add(new CompletionKey(playerId, demonId));
                }
            }
        });

        List<CompletionKey> removals = new ArrayList<>();
        existing.forEach((playerId, demonIds) ->
                demonIds.forEach(demonId -> removals.add(new CompletionKey(playerId, demonId))));

        var updates = jdbc.getJdbcOperations();
        if (!removals.isEmpty()) {
            updates.batchUpdate("DELETE FROM player_completed_demons WHERE player_id = ? AND demon_id = ?",
                    removals, WRITE_BATCH_SIZE, this::bind);
        }
        if (!additions.isEmpty()) {
            updates.batchUpdate("INSERT INTO player_completed_demons (player_id, demon_id) VALUES (?, ?)",
                    additions, WRITE_BATCH_SIZE, this::bind);
        }
    }

    private void bind(PreparedStatement statement, CompletionKey completion) throws SQLException {
        statement.setObject(1, completion.playerId());
        statement.setObject(2, completion.demonId());
    }

    private record CompletionKey(UUID playerId, UUID demonId) {
    }
}
