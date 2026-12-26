package com.migration;

import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.UrlResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

// The app's own Flyway and Hibernate settings from src/main/resources/application.yml. The test
// application.yml hides that file on the classpath, so the migration tests read it here and run
// with the real settings rather than a copy of them.
final class MainConfig {

    private MainConfig() {
    }

    static Map<String, String> flywayAndJpaSettings() {
        Properties properties = load();
        Map<String, String> settings = new LinkedHashMap<>();
        // YAML values such as true and 0 aren't strings, which stringPropertyNames() would skip.
        properties.forEach((name, value) -> {
            if (name.toString().startsWith("spring.flyway.") || name.toString().startsWith("spring.jpa.")) {
                settings.put(name.toString(), value.toString());
            }
        });
        return settings;
    }

    // As command-line arguments, which outrank every application.yml.
    static String[] asArguments(Map<String, String> settings) {
        return settings.entrySet().stream().map(setting -> "--" + setting.getKey() + "=" + setting.getValue())
                .toArray(String[]::new);
    }

    private static Properties load() {
        try {
            for (URL url : Collections.list(MainConfig.class.getClassLoader().getResources("application.yml"))) {
                if (!url.getPath().contains("test-classes")) {
                    YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
                    yaml.setResources(new UrlResource(url));
                    return yaml.getObject();
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        throw new IllegalStateException("The main application.yml isn't on the test classpath");
    }
}
