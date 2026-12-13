package org.dromara.config;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("dev")
@Tag("prod")
class ApplicationYamlSourceTest {

    private final YamlPropertySourceLoader loader = new YamlPropertySourceLoader();

    @Test
    void sourceYamlShouldBeParseableWithoutMavenFiltering() {
        assertYamlCanBeLoaded("application.yml");
        assertYamlCanBeLoaded("application-dev.yml");
    }

    @Test
    void unfilteredSourceShouldUseIdeDefaults() throws IOException {
        MockEnvironment environment = loadApplicationEnvironment();

        assertEquals("dev", environment.getProperty("spring.profiles.active"));
        assertEquals("info", environment.getProperty("logging.level.org.dromara"));
    }

    @Test
    void filteredSelectorsShouldKeepMavenProfileDefaults() throws IOException {
        MockEnvironment environment = loadApplicationEnvironment()
            .withProperty("sparkone.build.selected-profile", "prod")
            .withProperty("sparkone.build.selected-logging-level", "warn");

        assertEquals("prod", environment.getProperty("spring.profiles.active"));
        assertEquals("warn", environment.getProperty("logging.level.org.dromara"));
    }

    private void assertYamlCanBeLoaded(String fileName) {
        FileSystemResource resource = new FileSystemResource("src/main/resources/" + fileName);
        assertDoesNotThrow(() -> load(resource), fileName + " must be valid YAML before Maven filtering");
    }

    private void load(FileSystemResource resource) throws IOException {
        loader.load(resource.getFilename(), resource);
    }

    private MockEnvironment loadApplicationEnvironment() throws IOException {
        FileSystemResource resource = new FileSystemResource("src/main/resources/application.yml");
        List<PropertySource<?>> propertySources = loader.load(resource.getFilename(), resource);
        MockEnvironment environment = new MockEnvironment();
        propertySources.forEach(environment.getPropertySources()::addLast);
        return environment;
    }
}
