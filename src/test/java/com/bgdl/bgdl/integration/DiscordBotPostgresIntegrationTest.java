package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.enums.DiscordDecisionOutcome;
import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.request.DiscordDecisionResult;
import com.bgdl.bgdl.models.request.DiscordRoleRule;
import com.bgdl.bgdl.services.impl.DiscordBotService;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfSystemProperty(named = "bgdl.test.postgres.url", matches = "jdbc:postgresql:.*")
@DataJpaTest(showSql = false, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(DiscordBotService.class)
class DiscordBotPostgresIntegrationTest {
    private static final String DISCORD_ID = "123456789012345670";
    private static final String GUILD_ID = "123456789012345671";
    private static final String ROLE_ID = "123456789012345672";
    private final UUID recordId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Autowired private JdbcTemplate jdbc;
    @Autowired private DiscordBotService service;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("bgdl.test.postgres.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("bgdl.test.postgres.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("bgdl.test.postgres.password", ""));
    }

    @BeforeEach
    void seed() {
        UUID demonId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO demons (id, created_at, updated_at, level_title, level_id, creator_name, creator_id,
                    description, music_name, music_id, music_creator_name, requirement, position, points, difficulty)
                VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'Top Demon', 800000, 'Creator', 1,
                    'Description', 'Music', 1, 'Artist', 100, 1, 323, 'EXTREME')
                """, demonId);
        jdbc.update("""
                INSERT INTO players (id, created_at, updated_at, name, points, rank, beat_top_demon)
                VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'Victor', 323, 1, TRUE)
                """, playerId);
        jdbc.update("""
                INSERT INTO users (id, created_at, updated_at, email, role, provider, enabled,
                    player_id, discord_id, discord_linked_at)
                VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'discord-test@example.invalid', 'USER', 'LOCAL', TRUE,
                    ?, ?, CURRENT_TIMESTAMP)
                """, userId, playerId, DISCORD_ID);
        jdbc.update("""
                INSERT INTO record_submissions (id, created_at, updated_at, progress, youtube_url, raw_footage_url,
                    status, holder_id, demon_id)
                VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 100, 'https://example.invalid/video',
                    'https://example.invalid/raw', 'PENDING', ?, ?)
                """, recordId, playerId, demonId);
    }

    @Test
    void outboxRollsBackLeasesRetriesAndIgnoresRepeatedStatus() {
        jdbc.execute("SAVEPOINT before_decision");
        setStatus("REJECTED");
        jdbc.execute("ROLLBACK TO SAVEPOINT before_decision");
        assertTrue(service.claimDecision().isEmpty());

        setStatus("ACCEPTED");
        setStatus("ACCEPTED");
        var claim = service.claimDecision().orElseThrow();
        assertEquals(DISCORD_ID, claim.discordId());
        assertEquals(RecordSubmissionStatus.ACCEPTED, claim.status());
        assertTrue(service.claimDecision().isEmpty());
        long id = Long.parseLong(claim.id());
        assertFalse(service.completeDecision(id, new DiscordDecisionResult(UUID.randomUUID(), DiscordDecisionOutcome.SENT)));
        assertTrue(service.completeDecision(id, new DiscordDecisionResult(claim.leaseId(), DiscordDecisionOutcome.RETRY)));
        assertTrue(service.claimDecision().isEmpty());

        jdbc.update("UPDATE discord_record_decisions SET available_at = CURRENT_TIMESTAMP WHERE id = ?", id);
        var retry = service.claimDecision().orElseThrow();
        assertEquals(claim.id(), retry.id());
        assertTrue(service.completeDecision(id, new DiscordDecisionResult(retry.leaseId(), DiscordDecisionOutcome.SENT)));
        assertTrue(service.claimDecision().isEmpty());
    }

    @Test
    void unlinkAndRelinkSkipsOldDecisionsAndRestoresLeaderboardEligibility() {
        assertTrue(service.findPlayer(DISCORD_ID).orElseThrow().beatTopDemon());
        assertEquals(323, service.listPlayers("").getFirst().points());
        assertTrue(service.listPlayers(DISCORD_ID).isEmpty());
        setStatus("ACCEPTED");
        jdbc.update("UPDATE users SET discord_id = NULL, discord_linked_at = NULL WHERE id = ?", userId);
        assertTrue(service.findPlayer(DISCORD_ID).isEmpty());
        setStatus("REJECTED");
        jdbc.update("""
                UPDATE users SET discord_id = ?, discord_linked_at = CURRENT_TIMESTAMP + INTERVAL '1 second' WHERE id = ?
                """, DISCORD_ID, userId);
        var claim = service.claimDecision().orElseThrow();
        assertNull(claim.discordId());
        assertTrue(service.claimDecision().isEmpty());
        assertTrue(service.findPlayer(DISCORD_ID).isPresent());
    }

    @Test
    void expiredDecisionsAreIneligibleBeforeTheSeparateCleanup() {
        setStatus("ACCEPTED");
        jdbc.update("UPDATE discord_record_decisions SET decided_at = CURRENT_TIMESTAMP - INTERVAL '31 days'");
        assertTrue(service.claimDecision().isEmpty());
        assertEquals(1, countExpiredDecisions());

        setStatus("REJECTED");
        service.purgeExpiredDecisions();
        assertEquals(0, countExpiredDecisions());
        assertEquals(RecordSubmissionStatus.REJECTED, service.claimDecision().orElseThrow().status());
    }

    @Test
    void roleRulesPersistPerGuildAndRetireForCleanup() {
        service.saveRule(GUILD_ID, ROLE_ID, new DiscordRoleRule(new BigDecimal("100.25"), 5, true));
        assertTrue(service.listRules(GUILD_ID).getFirst().topDemon());
        assertTrue(service.listRules(DISCORD_ID).isEmpty());
        service.saveRule(GUILD_ID, ROLE_ID, new DiscordRoleRule(null, 10, false));
        assertEquals(10, service.listRules(GUILD_ID).getFirst().maxRank());
        assertTrue(service.retireRule(GUILD_ID, ROLE_ID));
        var retired = service.listRules(GUILD_ID).getFirst();
        assertNull(retired.maxRank());
        assertNull(retired.minPoints());
        assertFalse(retired.topDemon());
    }

    private void setStatus(String status) {
        jdbc.update("UPDATE record_submissions SET status = ? WHERE id = ?", status, recordId);
    }

    private int countExpiredDecisions() {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM discord_record_decisions WHERE decided_at < CURRENT_TIMESTAMP - INTERVAL '30 days'
                """, Integer.class);
        return count;
    }
}
