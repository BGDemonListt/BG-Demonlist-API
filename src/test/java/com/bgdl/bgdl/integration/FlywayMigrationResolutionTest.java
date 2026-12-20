package com.bgdl.bgdl.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FlywayMigrationResolutionTest {
    @Test
    void resolvesClasspathMigrationsWithoutDuplicateVersions() {
        Flyway flyway = Flyway.configure()
                .dataSource("jdbc:h2:mem:flyway_migration_resolution", "sa", "")
                .load();

        assertTrue(flyway.info().pending().length > 0, "No migrations found");
    }
}
