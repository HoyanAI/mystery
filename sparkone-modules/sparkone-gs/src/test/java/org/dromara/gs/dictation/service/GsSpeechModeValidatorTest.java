package org.dromara.gs.dictation.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("dev")
@Tag("prod")
class GsSpeechModeValidatorTest {

    @Test
    void mockOnlyAllowedInDev() {
        assertDoesNotThrow(() -> GsSpeechModeValidator.validate("mock", true));
        assertThrows(IllegalStateException.class, () -> GsSpeechModeValidator.validate("mock", false));
        assertDoesNotThrow(() -> GsSpeechModeValidator.validate("off", false));
        assertDoesNotThrow(() -> GsSpeechModeValidator.validate(null, false));
        assertThrows(IllegalStateException.class, () -> GsSpeechModeValidator.validate("real", true));
    }
}
