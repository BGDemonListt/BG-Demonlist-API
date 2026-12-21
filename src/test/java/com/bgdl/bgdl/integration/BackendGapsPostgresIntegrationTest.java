package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.recordSubmissions.RecordOrderConflictException;
import com.bgdl.bgdl.models.request.RecordOrderRequest;
import com.bgdl.bgdl.models.request.RecordSubmissionRequest;
import com.bgdl.bgdl.models.response.PublicRecordResponse;
import com.bgdl.bgdl.models.response.RecordOrderResponse;
import com.bgdl.bgdl.services.LeaderboardService;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.RecordSubmissionService;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(showSql = false, properties = {
        "spring.flyway.enabled=true",
        "spring.datasource.hikari.schema=public",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BackendGapsPostgresIntegrationTest extends CommunityEventPostgresContract {
    @Autowired private DataSource dataSource;
    @Autowired private RecordSubmissionService records;
    @Autowired private PlayerService players;
    @Autowired private LeaderboardService leaderboard;
    @Autowired private TransactionTemplate transactions;

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Test
    void reordersAcrossPagesAndTransfersFirstVictorBetweenProfiles() {
        long levelId = 99801L;
        var level = demon(levelId, 10);
        var oldVictor = player("Old Victor", 50, 2);
        var newVictor = player("New Victor", 60, 1);
        var partial = player("Partial Run", 0, null);
        final UUID firstId = record(oldVictor, level, 100, RecordSubmissionStatus.ACCEPTED, 1)
                .getId();
        final UUID secondId = record(newVictor, level, 100, RecordSubmissionStatus.ACCEPTED, 2)
                .getId();
        final UUID partialId = record(partial, level, 80, RecordSubmissionStatus.ACCEPTED, 3)
                .getId();
        final UUID pendingId = record(player("Awaiting Approval", 0, null), level, 100,
                RecordSubmissionStatus.PENDING, 0).getId();
        UUID deletedId = record(player("Deleted Record", 0, null), level, 100,
                RecordSubmissionStatus.ACCEPTED, 0).getId();
        new JdbcTemplate(dataSource).update(
                "UPDATE record_submissions SET deleted_at = now() WHERE id = ?", deletedId);

        var baseline = records.getOrder(levelId, 1, 2);
        assertEquals(0, baseline.revision());
        assertEquals(3, baseline.records().getTotalElements());
        assertEquals(List.of(firstId, secondId), baseline.records().getContent().stream()
                .map(RecordOrderResponse.Entry::id).toList());
        assertEquals(1, players.getPlayerDetails(oldVictor.getId()).getFirstVictorsCount());
        assertEquals(0, players.getPlayerDetails(newVictor.getId()).getFirstVictorsCount());

        for (List<UUID> invalid : List.of(List.of(firstId, secondId), List.of(firstId, firstId, secondId),
                List.of(firstId, secondId, pendingId), List.of(firstId, secondId, deletedId),
                List.of(firstId, secondId, UUID.randomUUID()))) {
            var invalidOrder = new RecordOrderRequest(baseline.revision(), invalid);
            assertThrows(BadRequestException.class, () -> records.replaceOrder(levelId, invalidOrder));
        }
        assertEquals(0, records.getOrder(levelId, 1, 100).revision());
        var newOrder = List.of(partialId, secondId, firstId);
        assertEquals(1,
                records.replaceOrder(levelId, new RecordOrderRequest(baseline.revision(), newOrder)));

        var pageOne = records.getPublicRecords(levelId, 1, 2);
        var pageTwo = records.getPublicRecords(levelId, 2, 2);
        assertEquals(newOrder, Stream.concat(pageOne.records().getContent().stream(),
                pageTwo.records().getContent().stream())
                .map(PublicRecordResponse::id).toList());
        assertEquals(2, pageOne.totalVictors());
        assertEquals(newVictor.getId(), pageOne.firstVictor().getId());
        assertEquals(newVictor.getId(), pageTwo.firstVictor().getId());
        assertEquals(0, players.getPlayerDetails(oldVictor.getId()).getFirstVictorsCount());
        assertEquals(1, players.getPlayerDetails(newVictor.getId()).getFirstVictorsCount());
        assertEquals(0, players.getPlayerDetails(partial.getId()).getFirstVictorsCount());
        verifyNoInteractions(leaderboard);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void approvalInsideAnotherTransactionAppendsAndInvalidatesTheOlderDraft() throws Exception {
        long levelId = 99802L;
        List<UUID> ids = transactions.execute(status -> {
            var level = demon(levelId, 11);
            return List.of(
                    record(player("Existing Approval", 0, null), level, 100,
                            RecordSubmissionStatus.ACCEPTED, 1).getId(),
                    record(player("New Approval", 0, null), level, 100,
                            RecordSubmissionStatus.PENDING, 0).getId());
        });
        var before = records.getOrder(levelId, 1, 100);
        var approvalWritten = new CountDownLatch(1);
        var allowApprovalCommit = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var approval = executor.submit(() -> transactions.executeWithoutResult(status -> {
                RecordSubmissionRequest decision = new RecordSubmissionRequest();
                decision.setId(ids.get(1));
                decision.setStatus(RecordSubmissionStatus.ACCEPTED);
                records.update(decision);
                approvalWritten.countDown();
                try {
                    assertTrue(allowApprovalCommit.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interrupted);
                }
            }));
            try {
                assertTrue(approvalWritten.await(10, TimeUnit.SECONDS));
                var reorder = executor.submit(() -> assertThrows(RecordOrderConflictException.class,
                        () -> records.replaceOrder(levelId, new RecordOrderRequest(before.revision(),
                                List.of(ids.getFirst())))));
                allowApprovalCommit.countDown();
                approval.get(10, TimeUnit.SECONDS);
                reorder.get(10, TimeUnit.SECONDS);
                var after = records.getOrder(levelId, 1, 100);
                assertEquals(before.revision() + 1, after.revision());
                assertEquals(ids, after.records().getContent().stream()
                        .map(RecordOrderResponse.Entry::id).toList());
            } finally {
                allowApprovalCommit.countDown();
            }
        } finally {
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            jdbc.update("""
                    DELETE FROM record_submissions
                    WHERE demon_id = (SELECT id FROM demons WHERE level_id = ?)
                    """, levelId);
            jdbc.update("DELETE FROM demons WHERE level_id = ?", levelId);
            jdbc.update("DELETE FROM players WHERE name IN ('Existing Approval', 'New Approval')");
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void upgradesExistingDemonsAndLeavesLegacyRecordsUnpositioned() throws Exception {
        String schema = "thumbnail_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate cleanup = new JdbcTemplate(dataSource);
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                    .target("16").load().migrate();
            try (Connection connection = dataSource.getConnection()) {
                connection.setSchema(schema);
                JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                UUID demonId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO demons (id, created_at, updated_at, level_title, level_id,
                            creator_name, creator_id, description, level_password, music_name, music_id,
                            music_creator_name, music_url, requirement, position, points, difficulty)
                        VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'Existing Demon', 99101,
                            'Creator', 1, 'Description', 'copyable', 'Song', 1, 'Artist',
                            'https://example.com/song', 100, 1, 323, 'EXTREME')
                        """, demonId);
                UUID holderId = UUID.randomUUID();
                UUID recordId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO players (id, created_at, updated_at, name)
                        VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'Existing Victor')
                        """, holderId);
                jdbc.update("""
                        INSERT INTO record_submissions (id, created_at, updated_at, progress, youtube_url,
                            status, demon_id, holder_id, legacy_imported)
                        VALUES (?, TIMESTAMP '2024-01-01', TIMESTAMP '2024-01-01', 100,
                            'https://youtube.com/watch?v=test', 'ACCEPTED', ?, ?, TRUE)
                        """, recordId, demonId, holderId);
                Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
                assertNull(jdbc.queryForObject(
                        "SELECT display_position FROM record_submissions WHERE id = ?", Integer.class, recordId));
                assertEquals(0L, jdbc.queryForObject(
                        "SELECT record_order_revision FROM demons WHERE id = ?", Long.class, demonId));
                assertNull(jdbc.queryForObject("SELECT override_thumbnail FROM demons WHERE id = ?",
                        String.class, demonId));
                assertFalse(Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT override_thumbnail_enabled FROM demons WHERE id = ?", Boolean.class, demonId)));
                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                        "UPDATE demons SET override_thumbnail_enabled = TRUE WHERE id = ?", demonId));
                jdbc.update("UPDATE demons SET override_thumbnail = ?, override_thumbnail_enabled = TRUE WHERE id = ?",
                        "https://example.com/image.png", demonId);
            }
        } finally {
            cleanup.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
