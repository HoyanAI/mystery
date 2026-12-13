package org.dromara.common.satoken.core.validator;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("dev")
@Tag("prod")
class JwtSecretKeyValidatorTest {

    @Test
    void rejectsNullBlankShortAndPublicDefault() {
        assertThrows(IllegalStateException.class, () -> JwtSecretKeyValidator.validate(null));
        assertThrows(IllegalStateException.class, () -> JwtSecretKeyValidator.validate(""));
        assertThrows(IllegalStateException.class, () -> JwtSecretKeyValidator.validate("   "));
        assertThrows(IllegalStateException.class, () -> JwtSecretKeyValidator.validate("a".repeat(31)));
        assertThrows(IllegalStateException.class, () -> JwtSecretKeyValidator.validate("abcdefghijklmnopqrstuvwxyz"));
    }

    @Test
    void messageMentionsEnvVar() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> JwtSecretKeyValidator.validate(""));
        assertTrue(e.getMessage().contains("SA_TOKEN_JWT_SECRET"));
    }

    @Test
    void acceptsLongSecret() {
        assertDoesNotThrow(() -> JwtSecretKeyValidator.validate("x".repeat(32)));
        assertDoesNotThrow(() -> JwtSecretKeyValidator.validate("abcdefghijklmnopqrstuvwxyz0123456789"));
    }
}
