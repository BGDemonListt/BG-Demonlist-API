package com.bgdl.bgdl.integration;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIfSystemProperty(named = "bgdl.test.postgres.url", matches = "jdbc:postgresql:.*")
@DataJpaTest(showSql = false, properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class GuidelinesConfiguredPostgresIntegrationTest extends GuidelinesPostgresContract {
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("bgdl.test.postgres.url"));
        registry.add("spring.datasource.username", () -> System.getProperty("bgdl.test.postgres.user", "postgres"));
        registry.add("spring.datasource.password", () -> System.getProperty("bgdl.test.postgres.password", ""));
    }
}
