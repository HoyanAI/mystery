package org.dromara.common.security.config;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("dev")
@Tag("prod")
class ActuatorCredentialsTest {

    @Test
    void notConfiguredWhenAnyPartMissingOrBlank() {
        assertFalse(new ActuatorCredentials(null, null).isConfigured());
        assertFalse(new ActuatorCredentials("", "").isConfigured());
        assertFalse(new ActuatorCredentials("monitor", null).isConfigured());
        assertFalse(new ActuatorCredentials("monitor", "  ").isConfigured());
        assertFalse(new ActuatorCredentials(null, "secret").isConfigured());
        assertFalse(new ActuatorCredentials(" ", "secret").isConfigured());
    }

    @Test
    void configuredWhenBothPresent() {
        ActuatorCredentials c = new ActuatorCredentials("monitor", "secret");
        assertTrue(c.isConfigured());
        assertEquals("monitor:secret", c.basicAccount());
    }
}
