package org.dromara.gs.review.ai;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("dev")
@Tag("prod")
class GsAiModeValidatorTest {

    @Test
    void mockOnlyAllowedInDev() {
        assertDoesNotThrow(() -> GsAiModeValidator.validate("mock", true));
        assertThrows(IllegalStateException.class, () -> GsAiModeValidator.validate("mock", false));
        assertDoesNotThrow(() -> GsAiModeValidator.validate("off", false));
        assertDoesNotThrow(() -> GsAiModeValidator.validate(null, false));
        assertThrows(IllegalStateException.class, () -> GsAiModeValidator.validate("real", true));
    }
}
