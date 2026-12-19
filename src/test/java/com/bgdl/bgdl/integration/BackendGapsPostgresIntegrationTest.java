package com.bgdl.bgdl.integration;

import java.sql.Connection;
import java.util.UUID;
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
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(showSql = false, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BackendGapsPostgresIntegrationTest extends CommunityEventPostgresContract {
    @Autowired private DataSource dataSource;

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void upgradesExistingDemonsWithDisabledThumbnailOverrides() throws Exception {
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
                Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema).load().migrate();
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
