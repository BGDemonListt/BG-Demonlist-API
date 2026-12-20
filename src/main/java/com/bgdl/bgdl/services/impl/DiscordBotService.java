package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.DiscordDecisionOutcome;
import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.request.DiscordDecisionResult;
import com.bgdl.bgdl.models.request.DiscordRoleRule;
import com.bgdl.bgdl.models.response.DiscordBotDecision;
import com.bgdl.bgdl.models.response.DiscordBotPlayer;
import com.bgdl.bgdl.models.response.DiscordBotRoleRule;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DiscordBotService {
    private static final String LINKED_PLAYERS = """
            SELECT u.discord_id, COALESCE(p.points, 0) AS points, p.rank,
                   COALESCE(p.beat_top_demon, FALSE) AS beat_top_demon
            FROM users u LEFT JOIN players p ON p.id = u.player_id AND p.deleted_at IS NULL
            WHERE u.deleted_at IS NULL AND u.enabled AND u.discord_linked_at IS NOT NULL
              AND u.discord_id ~ '^[1-9][0-9]{16,19}$'
            """;

    private static final RowMapper<DiscordBotPlayer> PLAYER_MAPPER = (row, index) -> new DiscordBotPlayer(
            row.getString("discord_id"), row.getDouble("points"), row.getObject("rank", Integer.class),
            row.getBoolean("beat_top_demon"));

    private final JdbcTemplate jdbc;

    public List<DiscordBotPlayer> listPlayers(String after) {
        return jdbc.query(LINKED_PLAYERS + " AND u.discord_id > ? ORDER BY u.discord_id LIMIT 100",
                PLAYER_MAPPER, after);
    }

    public Optional<DiscordBotPlayer> findPlayer(String discordId) {
        return jdbc.query(LINKED_PLAYERS + " AND u.discord_id = ?", PLAYER_MAPPER, discordId).stream().findFirst();
    }

    public List<DiscordBotRoleRule> listRules(String guildId) {
        return jdbc.query("""
                SELECT role_id, min_points, max_rank, top_demon FROM discord_role_rules
                WHERE guild_id = ? ORDER BY role_id
                """, (row, index) -> new DiscordBotRoleRule(row.getString("role_id"), row.getBigDecimal("min_points"),
                row.getObject("max_rank", Integer.class), row.getBoolean("top_demon")), guildId);
    }

    public void saveRule(String guildId, String roleId, DiscordRoleRule rule) {
        jdbc.update("""
                INSERT INTO discord_role_rules (guild_id, role_id, min_points, max_rank, top_demon)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (guild_id, role_id) DO UPDATE
                SET min_points = EXCLUDED.min_points, max_rank = EXCLUDED.max_rank, top_demon = EXCLUDED.top_demon
                """, guildId, roleId, rule.minPoints(), rule.maxRank(), rule.topDemon());
    }

    public boolean retireRule(String guildId, String roleId) {
        return jdbc.update("""
                UPDATE discord_role_rules SET min_points = NULL, max_rank = NULL, top_demon = FALSE
                WHERE guild_id = ? AND role_id = ?
                """, guildId, roleId) > 0;
    }

    public Optional<DiscordBotDecision> claimDecision() {
        return jdbc.query("""
                WITH next_decision AS (
                    SELECT id FROM discord_record_decisions
                    WHERE outcome IS NULL AND available_at <= CURRENT_TIMESTAMP
                      AND decided_at >= CURRENT_TIMESTAMP - INTERVAL '30 days'
                    ORDER BY available_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
                ), claimed AS (
                    UPDATE discord_record_decisions d
                    SET lease_id = gen_random_uuid(), attempts = attempts + 1,
                        available_at = CURRENT_TIMESTAMP + INTERVAL '3 minutes'
                    FROM next_decision n WHERE d.id = n.id RETURNING d.*
                )
                SELECT c.id, c.lease_id, u.discord_id, c.level_title, c.progress, c.status, c.decided_at
                FROM claimed c
                LEFT JOIN players p ON p.id = c.player_id AND p.deleted_at IS NULL
                LEFT JOIN users u ON u.id = c.user_id AND u.player_id = p.id AND u.discord_id = c.discord_id
                    AND u.discord_linked_at = c.linked_at AND u.deleted_at IS NULL AND u.enabled
                """, (row, index) -> new DiscordBotDecision(row.getString("id"), row.getObject("lease_id", UUID.class),
                        row.getString("discord_id"), row.getString("level_title"), row.getInt("progress"),
                        RecordSubmissionStatus.valueOf(row.getString("status")),
                        row.getObject("decided_at", OffsetDateTime.class))).stream().findFirst();
    }

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void purgeExpiredDecisions() {
        jdbc.update("""
                DELETE FROM discord_record_decisions WHERE id IN (
                    SELECT id FROM discord_record_decisions
                    WHERE decided_at < CURRENT_TIMESTAMP - INTERVAL '30 days'
                    ORDER BY decided_at LIMIT 1000 FOR UPDATE SKIP LOCKED
                )
                """);
    }

    public boolean completeDecision(long id, DiscordDecisionResult result) {
        if (result.outcome() == DiscordDecisionOutcome.RETRY) {
            return jdbc.update("""
                    UPDATE discord_record_decisions SET lease_id = NULL,
                        available_at = CURRENT_TIMESTAMP + INTERVAL '15 seconds' * POWER(2, LEAST(attempts, 8))
                    WHERE id = ? AND lease_id = ? AND outcome IS NULL
                    """, id, result.leaseId()) > 0;
        }
        return jdbc.update("""
                UPDATE discord_record_decisions SET outcome = ?, lease_id = NULL
                WHERE id = ? AND lease_id = ? AND outcome IS NULL
                """, result.outcome().name(), id, result.leaseId()) > 0;
    }
}
