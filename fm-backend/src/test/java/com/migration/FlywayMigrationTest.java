package com.migration;

import com.dto.PayeeMatchType;
import com.dto.PayeeSegmentRule;
import com.dto.PayeeTypeRule;
import com.dto.TransactionType;
import com.repository.PayeeSegmentRuleRepository;
import com.repository.PayeeTypeRuleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// A new PostgreSQL database: the app starts only if Flyway's migrations build the schema the
// entities expect (ddl-auto: validate). Needs Docker; skipped without it.
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true",
        "spring.flyway.baseline-version=0",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "finance.starting-segments.enabled=true"
})
@Testcontainers(disabledWithoutDocker = true)
class FlywayMigrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.4");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PayeeSegmentRuleRepository payeeSegmentRuleRepository;
    @Autowired private PayeeTypeRuleRepository payeeTypeRuleRepository;

    @AfterEach
    void tearDown() {
        payeeSegmentRuleRepository.deleteAll();
        payeeTypeRuleRepository.deleteAll();
    }

    @Test
    void everyMigrationRunsOnANewDatabaseAndTheEntitiesMatchTheSchema() {
        List<String> applied = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);

        assertEquals(List.of("1", "2"), applied);
        assertEquals(17, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM segment", Integer.class));
    }

    @Test
    void aPayeeCanHaveOnlyOneExactRule() {
        payeeSegmentRuleRepository.saveAndFlush(new PayeeSegmentRule("TESCO", "Supermarket"));

        assertThrows(DataIntegrityViolationException.class,
                () -> payeeSegmentRuleRepository.saveAndFlush(new PayeeSegmentRule("TESCO", "Leisure")));
    }

    @Test
    void aContainsPatternIsUniqueIgnoringCaseButCanShareAnExactRulesText() {
        payeeSegmentRuleRepository.saveAndFlush(new PayeeSegmentRule("TESCO", "Supermarket"));
        payeeSegmentRuleRepository.saveAndFlush(new PayeeSegmentRule("tesco", "Supermarket", PayeeMatchType.CONTAINS));

        assertThrows(DataIntegrityViolationException.class, () -> payeeSegmentRuleRepository.saveAndFlush(
                new PayeeSegmentRule("Tesco", "Leisure", PayeeMatchType.CONTAINS)));
    }

    @Test
    void aPayeeCanHaveOnlyOneTypeRule() {
        payeeTypeRuleRepository.saveAndFlush(new PayeeTypeRule("RAINY DAY", TransactionType.TRANSFER));

        assertThrows(DataIntegrityViolationException.class,
                () -> payeeTypeRuleRepository.saveAndFlush(new PayeeTypeRule("RAINY DAY", TransactionType.SPENDING)));
    }
}
