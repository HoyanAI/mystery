package org.dromara.gs.common;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("dev")
@Tag("prod")
class GsMockSwitchValidatorTest {

    @Test
    void devAllowsAll() {
        assertDoesNotThrow(() -> GsMockSwitchValidator.validate("123456", true, "local", true));
    }

    @Test
    void nonDevRejectsEachSwitch() {
        assertThrows(IllegalStateException.class, () -> GsMockSwitchValidator.validate("123456", false, "s3", false));
        assertThrows(IllegalStateException.class, () -> GsMockSwitchValidator.validate("", true, "s3", false));
        assertThrows(IllegalStateException.class, () -> GsMockSwitchValidator.validate("", false, "local", false));
    }

    @Test
    void nonDevAllowsCleanConfig() {
        assertDoesNotThrow(() -> GsMockSwitchValidator.validate("", false, "s3", false));
        assertDoesNotThrow(() -> GsMockSwitchValidator.validate(null, false, "s3", false));
    }
}
