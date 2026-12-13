package org.dromara.web.util;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("dev")
@Tag("prod")
class SocialAuthStateSecretValidationTest {

    @Test
    void rejectsNullBlankShortAndPlaceholder() {
        assertThrows(IllegalStateException.class, () -> SocialAuthStateHolder.validate(null));
        assertThrows(IllegalStateException.class, () -> SocialAuthStateHolder.validate(""));
        assertThrows(IllegalStateException.class, () -> SocialAuthStateHolder.validate("   "));
        assertThrows(IllegalStateException.class, () -> SocialAuthStateHolder.validate("change-me-please"));
        assertThrows(IllegalStateException.class, () -> SocialAuthStateHolder.validate("a".repeat(31)));
    }

    @Test
    void messageMentionsEnvVar() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> SocialAuthStateHolder.validate(""));
        assertTrue(e.getMessage().contains("SOCIAL_STATE_SECRET"));
    }

    @Test
    void acceptsLongSecret() {
        assertDoesNotThrow(() -> SocialAuthStateHolder.validate("x".repeat(32)));
    }
}
