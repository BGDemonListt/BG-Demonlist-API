package com.bgdl.bgdl.integration;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

abstract class CommunityEventPostgresContract extends BackendGapContract {
    @Autowired private DataSource eventDataSource;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void upgradesV19PreservingEventsAndCustomBadgesAndSeedsFeaturedEvents() throws Exception {
        String schema = "event_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate cleanup = new JdbcTemplate(eventDataSource);
        try {
            Flyway.configure().dataSource(eventDataSource).schemas(schema).defaultSchema(schema)
                    .target("19").load().migrate();
            try (Connection connection = eventDataSource.getConnection()) {
                connection.setSchema(schema);
                JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                UUID existingEvent = UUID.randomUUID();
                UUID customBadge = UUID.randomUUID();
                UUID lucid = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO community_events (id, created_at, updated_at, title_bg, title_en,
                            started_at, ends_at, active)
                        VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'Existing', 'Existing',
                            TIMESTAMP '2026-01-01', TIMESTAMP '2026-02-01', FALSE)
                        """, existingEvent);
                jdbc.update("""
                        INSERT INTO badges (id, created_at, updated_at, code, name, icon_path, rule)
                        VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'EXTENDED_OF_THE_MONTH',
                            'Custom Extended', '/custom.png', 'MANUAL')
                        """, customBadge);
                jdbc.update("UPDATE badges SET icon_path = '/custom-hardest.png' WHERE code = 'TOP_DEMON'");
                insertDemon(jdbc, lucid, "LuCiD NiGhTmArEs", 99121, 51, false);
                insertDemon(jdbc, UUID.randomUUID(), "Cataclysm", 99122, 151, true);

                Flyway flyway = Flyway.configure().dataSource(eventDataSource).schemas(schema)
                        .defaultSchema(schema).load();
                flyway.migrate();
                assertEquals(4L, jdbc.queryForObject("SELECT COUNT(*) FROM community_events", Long.class));
                assertEquals(5L, jdbc.queryForObject("SELECT COUNT(*) FROM badges", Long.class));
                assertEquals("Existing", jdbc.queryForObject(
                        "SELECT title_en FROM community_events WHERE id = ?", String.class, existingEvent));
                assertNull(jdbc.queryForObject("SELECT banner_image FROM community_events WHERE id = ?",
                        String.class, existingEvent));
                assertEquals(lucid, jdbc.queryForObject(
                        "SELECT demon_id FROM community_events WHERE title_en LIKE 'Extended Demon%'", UUID.class));
                assertEquals(customBadge, jdbc.queryForObject(
                        "SELECT badge_id FROM community_events WHERE title_en LIKE 'Extended Demon%'", UUID.class));
                assertEquals("/custom.png", jdbc.queryForObject(
                        "SELECT icon_path FROM badges WHERE id = ?", String.class, customBadge));
                assertEquals("/custom-hardest.png", jdbc.queryForObject(
                        "SELECT icon_path FROM badges WHERE code = 'TOP_DEMON'", String.class));
                assertNull(jdbc.queryForObject(
                        "SELECT demon_id FROM community_events WHERE title_en LIKE 'Beginner Demon%'", UUID.class));
                assertNull(jdbc.queryForObject(
                        "SELECT ends_at FROM community_events WHERE title_en LIKE 'Race to the Top%'",
                        LocalDateTime.class));
                assertEquals(2L, jdbc.queryForObject("""
                        SELECT COUNT(*) FROM community_events WHERE active AND ends_at IS NOT NULL
                            AND started_at = DATE_TRUNC('month', CURRENT_TIMESTAMP)
                            AND ends_at = DATE_TRUNC('month', CURRENT_TIMESTAMP) + INTERVAL '1 month'
                        """, Long.class));
                assertEquals(3L, jdbc.queryForObject("""
                        SELECT COUNT(*) FROM community_events WHERE active
                            AND banner_image LIKE '/files/events/%' AND badge_image LIKE '/files/events/%'
                        """, Long.class));
                assertTrue(jdbc.queryForObject("""
                        SELECT rule = 'MANUAL' AND icon_path = '/files/events/badge-novice.png'
                        FROM badges WHERE code = 'NOVICE_OF_THE_MONTH'
                        """, Boolean.class));
                jdbc.update("UPDATE community_events SET ends_at = NULL WHERE id = ?", existingEvent);
                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                        "UPDATE community_events SET ends_at = started_at WHERE id = ?", existingEvent));
                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                        "UPDATE community_events SET ends_at = started_at - INTERVAL '1 day' WHERE id = ?",
                        existingEvent));
                flyway.migrate();
                assertEquals(4L, jdbc.queryForObject("SELECT COUNT(*) FROM community_events", Long.class));
            }
        } finally {
            cleanup.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    private void insertDemon(JdbcTemplate jdbc, UUID id, String title, long levelId, int position, boolean deleted) {
        jdbc.update("""
                INSERT INTO demons (id, created_at, updated_at, deleted_at, level_title, level_id,
                    creator_name, creator_id, description, music_name, music_creator_name,
                    requirement, position, points, difficulty)
                VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?, ?, ?, 'Creator', 1, '',
                    'Song', 'Artist', 100, ?, 0, 'EXTREME')
                """, id, deleted ? LocalDateTime.now() : null, title, levelId, position);
    }
}
