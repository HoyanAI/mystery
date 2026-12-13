package org.dromara.common.encrypt.properties;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("dev")
@Tag("prod")
class ApiDecryptPropertiesTest {

    @Test
    void disabledSkipsValidation() {
        assertDoesNotThrow(() -> ApiDecryptProperties.validate(false, null, null));
        assertDoesNotThrow(() -> ApiDecryptProperties.validate(null, "", ""));
    }

    @Test
    void enabledRejectsBlankKeys() {
        assertThrows(IllegalStateException.class, () -> ApiDecryptProperties.validate(true, null, "k"));
        assertThrows(IllegalStateException.class, () -> ApiDecryptProperties.validate(true, "  ", "k"));
        assertThrows(IllegalStateException.class, () -> ApiDecryptProperties.validate(true, "k", ""));
        assertThrows(IllegalStateException.class, () -> ApiDecryptProperties.validate(true, "k", null));
    }

    @Test
    void messageMentionsEnvVar() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
            () -> ApiDecryptProperties.validate(true, "", "k"));
        assertTrue(e.getMessage().contains("API_DECRYPT_PUBLIC_KEY"));
        e = assertThrows(IllegalStateException.class, () -> ApiDecryptProperties.validate(true, "k", ""));
        assertTrue(e.getMessage().contains("API_DECRYPT_PRIVATE_KEY"));
    }

    @Test
    void enabledAcceptsBothKeys() {
        assertDoesNotThrow(() -> ApiDecryptProperties.validate(true, "pub", "pri"));
    }
}
