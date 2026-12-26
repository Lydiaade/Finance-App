package com.migration;

import com.FinanceManagerApplication;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

// ddl-auto: validate only checks that tables and columns exist with compatible types, so this
// compares the schema Flyway builds with the one Hibernate would build from the entities: columns
// with their types and nullability, constraints and indexes. A new entity rule without a migration
// (or a migration without the entity change) fails here. Needs Docker; skipped without it.
@Testcontainers(disabledWithoutDocker = true)
class SchemaMatchesEntitiesTest {

    // Only in the migrations: Flyway's own table, and the case-insensitive index on "contains"
    // patterns, which an entity can't describe.
    private static final String NOT_FROM_ENTITIES = "('flyway_schema_history', 'flyway_schema_history_pk', "
            + "'flyway_schema_history_s_idx', 'uk_payee_segment_rules_contains_pattern')";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.4");

    private JdbcTemplate jdbcFor(String database) {
        String url = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + database);
        return new JdbcTemplate(new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    private List<String> describe(JdbcTemplate jdbc) {
        List<String> schema = jdbc.queryForList(
                "SELECT 'column ' || table_name || '.' || column_name || ' ' || data_type"
                        + " || COALESCE('(' || character_maximum_length || ')', '')"
                        + " || COALESCE(' ' || numeric_precision || ',' || numeric_scale, '')"
                        + " || CASE WHEN is_nullable = 'NO' THEN ' not null' ELSE '' END"
                        + " FROM information_schema.columns WHERE table_schema = 'public'"
                        + " AND table_name NOT IN " + NOT_FROM_ENTITIES, String.class);
        schema.addAll(jdbc.queryForList(
                "SELECT 'constraint ' || conrelid::regclass || ' ' || conname || ' ' || pg_get_constraintdef(oid)"
                        + " FROM pg_constraint WHERE connamespace = 'public'::regnamespace AND contype <> 'n'"
                        + " AND conname NOT IN " + NOT_FROM_ENTITIES, String.class));
        schema.addAll(jdbc.queryForList(
                "SELECT 'index ' || indexdef FROM pg_indexes WHERE schemaname = 'public'"
                        + " AND indexname NOT IN " + NOT_FROM_ENTITIES, String.class));
        schema.addAll(jdbc.queryForList(
                "SELECT 'sequence ' || sequencename || ' ' || increment_by FROM pg_sequences WHERE schemaname = 'public'",
                String.class));
        schema.sort(String::compareTo);
        return schema;
    }

    @Test
    void theMigrationsBuildTheSchemaTheEntitiesDescribe() {
        jdbcFor(POSTGRES.getDatabaseName()).execute("CREATE DATABASE hibernate_built");
        String hibernateUrl = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/hibernate_built");
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(FinanceManagerApplication.class).run(
                "--spring.datasource.url=" + hibernateUrl,
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.datasource.driver-class-name=org.postgresql.Driver",
                "--spring.flyway.enabled=false",
                "--spring.jpa.hibernate.ddl-auto=create",
                "--spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
                "--finance.starting-segments.enabled=false",
                "--server.port=0")) {
            // Starting the app is what builds the schema.
        }
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .load()
                .migrate();

        assertEquals(describe(jdbcFor("hibernate_built")), describe(jdbcFor(POSTGRES.getDatabaseName())));
    }
}
