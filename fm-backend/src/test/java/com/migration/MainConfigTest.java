package com.migration;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Runs without Docker: the app lets Flyway change the schema and only has Hibernate check it.
class MainConfigTest {

    @Test
    void hibernateValidatesTheSchemaRatherThanChangingIt() {
        Map<String, String> settings = MainConfig.flywayAndJpaSettings();

        assertEquals("validate", settings.get("spring.jpa.hibernate.ddl-auto"));
        assertEquals("true", settings.get("spring.flyway.baseline-on-migrate"));
        assertEquals("0", settings.get("spring.flyway.baseline-version"));
    }
}
