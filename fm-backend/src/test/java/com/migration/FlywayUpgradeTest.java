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
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A database Hibernate built before Flyway, with data in it, such as an old backup. The app refuses to
// start on it rather than adopt it; starting once with the restore settings (see CLAUDE.md) baselines
// it, adds what it lacks, and keeps every row. Needs Docker; skipped without it.
@Testcontainers(disabledWithoutDocker = true)
class FlywayUpgradeTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.4");

    private final Map<String, String> mainSettings = MainConfig.flywayAndJpaSettings();
    private JdbcTemplate jdbc;

    @BeforeEach
    void buildTheOldSchema() throws SQLException {
        DataSource dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/hibernate-built-schema.sql"));
        }
        jdbc.update("INSERT INTO bank_account (id, name, is_main_bank_account, current_balance) VALUES (1, 'Current', true, 100.00)");
        jdbc.update("INSERT INTO transaction (id, account_id, amount, paid_to, segment, date) VALUES (1, 1, -12.50, 'TESCO', 'Supermarket', DATE '2026-12-01')");
        jdbc.update("INSERT INTO payee_segment_rules (id, paid_to, segment, match_type) VALUES (1, 'TESCO', 'Supermarket', NULL)");
        jdbc.update("INSERT INTO payee_type_rules (id, paid_to, type) VALUES (1, 'TESCO', 'SPENDING')");
        jdbc.update("INSERT INTO bank_account (id, name, is_main_bank_account, account_type) VALUES (2, 'Old ISA', false, 'ISA')");
    }

    @AfterEach
    void dropEverything() {
        jdbc.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public");
    }

    private static final List<String> RESTORE_ARGUMENTS = List.of(
            "--spring.flyway.baseline-on-migrate=true", "--spring.flyway.baseline-version=0");

    // The app's own settings, or with the restore arguments added.
    private Flyway flyway(boolean restoring) {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .baselineOnMigrate(restoring || Boolean.parseBoolean(mainSettings.get("spring.flyway.baseline-on-migrate")))
                .baselineVersion(restoring ? "0" : mainSettings.getOrDefault("spring.flyway.baseline-version", "1"))
                .load();
    }

    private ConfigurableApplicationContext startApp(List<String> extraArguments) {
        List<String> arguments = new ArrayList<>(List.of(
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.datasource.driver-class-name=org.postgresql.Driver",
                "--spring.flyway.enabled=true",
                "--server.port=0"));
        arguments.addAll(List.of(MainConfig.asArguments(mainSettings)));
        arguments.addAll(extraArguments);
        return new SpringApplicationBuilder(FinanceManagerApplication.class).run(arguments.toArray(String[]::new));
    }

    private static boolean causedByFlyway(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof FlywayException) {
                return true;
            }
        }
        return false;
    }

    private List<String> appliedVersions() {
        return jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);
    }

    @Test
    void theAppsSettingsRefuseAnOldDatabaseAndLeaveItAsItWas() {
        assertThrows(FlywayException.class, () -> flyway(false).migrate());

        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name = 'flyway_schema_history'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM transaction", Integer.class));
    }

    @Test
    void restoringKeepsTheDataAndAddsWhatTheOldSchemaLacked() {
        flyway(true).migrate();

        assertEquals(new BigDecimal("-12.50"), jdbc.queryForObject("SELECT amount FROM transaction WHERE id = 1", BigDecimal.class));
        assertEquals("EXACT", jdbc.queryForObject("SELECT match_type FROM payee_segment_rules WHERE id = 1", String.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM account_balances", Integer.class));
        assertEquals(Map.of("account_type", "SAVINGS", "isa_kind", "NOT_SET"),
                jdbc.queryForMap("SELECT account_type, isa_kind FROM bank_account WHERE id = 2"));
        assertEquals(List.of("0", "1", "2", "3", "4"), appliedVersions());
    }

    @Test
    void theAppWontStartOnAnOldDatabaseButStartsOnceRestoredAndAfterThat() {
        Exception refused = assertThrows(Exception.class, () -> startApp(List.of()).close());
        assertTrue(causedByFlyway(refused), "expected Flyway to stop the app, but: " + refused);

        try (ConfigurableApplicationContext restoring = startApp(RESTORE_ARGUMENTS)) {
            assertEquals(List.of("0", "1", "2", "3", "4"), appliedVersions());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM transaction", Integer.class));
        }
        try (ConfigurableApplicationContext normal = startApp(List.of())) {
            assertEquals(List.of("0", "1", "2", "3", "4"), appliedVersions());
        }
    }

    @Test
    void twoRulesForOnePayeeStopTheUniqueRulesMigrationWithoutLosingEither() {
        jdbc.update("INSERT INTO payee_type_rules (id, paid_to, type) VALUES (2, 'TESCO', 'TRANSFER')");

        assertThrows(FlywayException.class, () -> flyway(true).migrate());

        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM payee_type_rules", Integer.class));
        assertFalse(appliedVersions().contains("2"));
    }
}
