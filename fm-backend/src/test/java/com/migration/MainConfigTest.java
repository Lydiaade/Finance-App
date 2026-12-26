package com.migration;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

// Runs without Docker: the app lets Flyway change the schema, only has Hibernate check it, and never
// adopts a database that has tables but no Flyway history.
class MainConfigTest {

    @Test
    void hibernateValidatesTheSchemaRatherThanChangingIt() {
        Map<String, String> settings = MainConfig.flywayAndJpaSettings();

        assertEquals("validate", settings.get("spring.jpa.hibernate.ddl-auto"));
        assertFalse(settings.containsKey("spring.flyway.baseline-on-migrate"));
    }
}
