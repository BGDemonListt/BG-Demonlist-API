package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.models.entity.Guidelines;
import com.bgdl.bgdl.models.request.GuidelinesRequest;
import com.bgdl.bgdl.repositories.GuidelinesRepository;
import com.bgdl.bgdl.services.GuidelinesService;
import com.bgdl.bgdl.services.impl.GuidelinesServiceImpl;
import jakarta.persistence.EntityManager;
import java.sql.Connection;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import(GuidelinesServiceImpl.class)
abstract class GuidelinesPostgresContract {
    @Autowired private GuidelinesRepository repository;
    @Autowired private GuidelinesService service;
    @Autowired private EntityManager entityManager;
    @Autowired private DataSource dataSource;

    @Test
    void seedsPublishedTranslationsAndPersistsMarkdownReplacementWithoutChangingFormatting() {
        var original = service.get();
        assertTrue(original.markdownBg().startsWith("# Правила и насоки на BGDL\n"));
        assertTrue(original.markdownEn().startsWith("# BGDL Rules & Guidelines\n"));
        assertTrue(original.markdownEn().contains("  - Always ask a list admin"));
        assertNotNull(original.updatedAt());

        GuidelinesRequest request = new GuidelinesRequest("# Правила\n\n- **Ново**  \n", "# Rules\n\n- **New**  \n");
        var updated = service.update(request);
        entityManager.clear();
        var reloaded = service.get();

        assertEquals(request.markdownBg(), reloaded.markdownBg());
        assertEquals(request.markdownEn(), reloaded.markdownEn());
        assertEquals(updated.updatedAt(), reloaded.updatedAt());
        assertTrue(reloaded.updatedAt().isAfter(original.updatedAt()));
        assertEquals(1, repository.count());
    }

    @Test
    void databaseRejectsAdditionalGuidelinesRows() {
        Guidelines extra = new Guidelines();
        extra.setMarkdownBg("# BG");
        extra.setMarkdownEn("# EN");
        assertThrows(DataIntegrityViolationException.class, () -> repository.saveAndFlush(extra));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void upgradesV20AndDoesNotOverwriteAdminEditsOnLaterStartup() throws Exception {
        String schema = "guidelines_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        JdbcTemplate cleanup = new JdbcTemplate(dataSource);
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                    .target("20").load().migrate();
            try (Connection connection = dataSource.getConnection()) {
                connection.setSchema(schema);
                JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                Long eventCount = jdbc.queryForObject("SELECT COUNT(*) FROM community_events", Long.class);
                Flyway flyway = Flyway.configure().dataSource(dataSource).schemas(schema).defaultSchema(schema)
                        .load();
                flyway.migrate();
                assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM guidelines", Long.class));
                assertEquals(eventCount, jdbc.queryForObject("SELECT COUNT(*) FROM community_events", Long.class));
                jdbc.update("UPDATE guidelines SET markdown_bg = ?, markdown_en = ?", "# Updated BG", "# Updated EN");
                flyway.migrate();
                assertEquals("# Updated BG", jdbc.queryForObject("SELECT markdown_bg FROM guidelines", String.class));
                assertEquals("# Updated EN", jdbc.queryForObject("SELECT markdown_en FROM guidelines", String.class));
                assertThrows(DataIntegrityViolationException.class,
                        () -> jdbc.update("UPDATE guidelines SET markdown_en = ''"));
                assertThrows(DataIntegrityViolationException.class,
                        () -> jdbc.update("UPDATE guidelines SET markdown_bg = NULL"));
            }
        } finally {
            cleanup.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
