package com.migration;

import com.FinanceManagerApplication;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

// A database Hibernate built before Flyway, with data in it: the first start under Flyway baselines
// it, adds what it lacks, and keeps every row. Needs Docker; skipped without it.
@Testcontainers(disabledWithoutDocker = true)
class FlywayUpgradeTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.4");

    private JdbcTemplate jdbc;

    @BeforeEach
    void buildTheOldSchema() {
        DataSource dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
        ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(dataSource),
                new ClassPathResource("db/hibernate-built-schema.sql"));
        jdbc.execute("SET search_path TO public");
        jdbc.update("INSERT INTO public.bank_account (id, name, is_main_bank_account, current_balance) VALUES (1, 'Current', true, 100.00)");
        jdbc.update("INSERT INTO public.transaction (id, account_id, amount, paid_to, segment, date) VALUES (1, 1, -12.50, 'TESCO', 'Supermarket', DATE '2026-12-01')");
        jdbc.update("INSERT INTO public.payee_segment_rules (id, paid_to, segment, match_type) VALUES (1, 'TESCO', 'Supermarket', NULL)");
        jdbc.update("INSERT INTO public.payee_type_rules (id, paid_to, type) VALUES (1, 'TESCO', 'SPENDING')");
    }

    @AfterEach
    void dropEverything() {
        jdbc.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
    }

    private Flyway flyway() {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();
    }

    @Test
    void theFirstStartKeepsTheDataAndAddsWhatTheOldSchemaLacked() {
        flyway().migrate();

        assertEquals(new BigDecimal("-12.50"), jdbc.queryForObject("SELECT amount FROM transaction WHERE id = 1", BigDecimal.class));
        assertEquals("EXACT", jdbc.queryForObject("SELECT match_type FROM payee_segment_rules WHERE id = 1", String.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM account_balances", Integer.class));
        assertEquals(List.of("0", "1", "2"), jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class));
    }

    @Test
    void afterUpgradingTheAppStartsAndTheEntitiesMatchTheSchema() {
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(FinanceManagerApplication.class)
                .properties(
                        "spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "spring.datasource.username=" + POSTGRES.getUsername(),
                        "spring.datasource.password=" + POSTGRES.getPassword(),
                        "spring.datasource.driver-class-name=org.postgresql.Driver",
                        "spring.flyway.enabled=true",
                        "spring.flyway.baseline-on-migrate=true",
                        "spring.flyway.baseline-version=0",
                        "spring.jpa.hibernate.ddl-auto=validate",
                        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
                        "finance.starting-segments.enabled=true",
                        "server.port=0")
                .run()) {
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM transaction", Integer.class));
        }
    }

    @Test
    void twoRulesForOnePayeeStopTheUniqueRulesMigrationWithoutLosingEither() {
        jdbc.update("INSERT INTO public.payee_type_rules (id, paid_to, type) VALUES (2, 'TESCO', 'TRANSFER')");

        assertThrows(FlywayException.class, () -> flyway().migrate());

        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM payee_type_rules", Integer.class));
        assertFalse(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success", String.class).contains("2"));
    }
}
