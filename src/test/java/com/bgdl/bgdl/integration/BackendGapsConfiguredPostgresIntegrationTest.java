package com.bgdl.bgdl.integration;

import java.sql.Connection;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfSystemProperty(named = "bgdl.test.postgres.url", matches = "jdbc:postgresql:.*")
@DataJpaTest(showSql = false, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BackendGapsConfiguredPostgresIntegrationTest extends CommunityEventPostgresContract {
    @Autowired private DataSource dataSource;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("bgdl.test.postgres.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("bgdl.test.postgres.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("bgdl.test.postgres.password", ""));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void upgradesExistingV11DataWithoutLosingNotesAndAllowsSofiaCity() throws Exception {
        String schema = "gap_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate cleanup = new JdbcTemplate(dataSource);
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                    .target("11").load().migrate();
            try (Connection connection = dataSource.getConnection()) {
                connection.setSchema(schema);
                JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                UUID playerId = UUID.randomUUID();
                UUID demonId = UUID.randomUUID();
                UUID recordId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO players (id, created_at, updated_at, name, region, points)
                        VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'Migration Player', 'SOFIA', 0)
                        """, playerId);
                jdbc.update("""
                        INSERT INTO demons (id, created_at, updated_at, level_title, level_id,
                            creator_name, creator_id, description, level_password, music_name, music_id,
                            music_creator_name, music_url, requirement, position, points, difficulty)
                        VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'Migration Demon', 99001,
                            'Creator', 1, 'Description', 'copyable', 'Song', 1, 'Artist',
                            'https://example.com/song', 100, 1, 323, 'EXTREME')
                        """, demonId);
                jdbc.update("""
                        INSERT INTO record_submissions (id, created_at, updated_at, progress, youtube_url,
                            raw_footage_url, description, status, demon_id, holder_id)
                        VALUES (?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 100, 'https://youtube.com/watch?v=test',
                            'https://example.com/raw', 'Existing notes', 'ACCEPTED', ?, ?)
                        """, recordId, demonId, playerId);

                Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();

                assertEquals("Existing notes", jdbc.queryForObject(
                        "SELECT description FROM record_submissions WHERE id = ?", String.class, recordId));
                assertNull(jdbc.queryForObject("SELECT game_version FROM demons WHERE id = ?", Integer.class, demonId));
                assertEquals("copyable", jdbc.queryForObject(
                        "SELECT level_password FROM demons WHERE id = ?", String.class, demonId));
                jdbc.update("UPDATE demons SET level_password = NULL WHERE id = ?", demonId);
                assertNull(jdbc.queryForObject("SELECT level_password FROM demons WHERE id = ?", String.class, demonId));
                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                        "UPDATE demons SET level_password = ' ' WHERE id = ?", demonId));
                assertEquals("Description", jdbc.queryForObject(
                        "SELECT description FROM demons WHERE id = ?", String.class, demonId));
                jdbc.update("UPDATE demons SET description = '', music_id = 0, music_url = NULL WHERE id = ?", demonId);
                assertEquals("", jdbc.queryForObject("SELECT description FROM demons WHERE id = ?", String.class, demonId));
                assertEquals(0L, jdbc.queryForObject("SELECT music_id FROM demons WHERE id = ?", Long.class, demonId));
                assertNull(jdbc.queryForObject("SELECT music_url FROM demons WHERE id = ?", String.class, demonId));
                jdbc.update("UPDATE demons SET music_id = NULL WHERE id = ?", demonId);
                assertNull(jdbc.queryForObject("SELECT music_id FROM demons WHERE id = ?", Long.class, demonId));
                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                        "UPDATE demons SET music_id = -1 WHERE id = ?", demonId));
                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                        "UPDATE demons SET music_url = ' ' WHERE id = ?", demonId));
                assertNull(jdbc.queryForObject("SELECT override_thumbnail FROM demons WHERE id = ?", String.class, demonId));
                assertFalse(Boolean.TRUE.equals(jdbc.queryForObject(
                        "SELECT override_thumbnail_enabled FROM demons WHERE id = ?", Boolean.class, demonId)));
                assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                        "UPDATE demons SET override_thumbnail_enabled = TRUE WHERE id = ?", demonId));
                jdbc.update("UPDATE record_submissions SET description = NULL WHERE id = ?", recordId);
                jdbc.update("UPDATE record_submissions SET description = '' WHERE id = ?", recordId);
                jdbc.update("UPDATE players SET region = 'SOFIA_CITY' WHERE id = ?", playerId);
                assertEquals("SOFIA_CITY", jdbc.queryForObject(
                        "SELECT region FROM players WHERE id = ?", String.class, playerId));
                assertEquals(5L, jdbc.queryForObject("SELECT COUNT(*) FROM badges", Long.class));
            }
        } finally {
            cleanup.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
