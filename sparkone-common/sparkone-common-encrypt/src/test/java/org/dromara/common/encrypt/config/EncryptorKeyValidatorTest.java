package org.dromara.common.encrypt.config;

import org.dromara.common.encrypt.enumd.AlgorithmType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("dev")
@Tag("prod")
class EncryptorKeyValidatorTest {

    @Test
    void rejectsEncodingOnlyAlgorithms() {
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(null, "0123456789abcdef"));
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(AlgorithmType.DEFAULT, "0123456789abcdef"));
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(AlgorithmType.BASE64, "0123456789abcdef"));
    }

    @Test
    void aesRequiresValidKeyLength() {
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(AlgorithmType.AES, null));
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(AlgorithmType.AES, "  "));
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(AlgorithmType.AES, "short"));
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(AlgorithmType.AES, "0123456789abcdef0"));
        assertDoesNotThrow(() -> EncryptorKeyValidator.validate(AlgorithmType.AES, "0123456789abcdef"));
        assertDoesNotThrow(() -> EncryptorKeyValidator.validate(AlgorithmType.AES, "0123456789abcdef01234567"));
        assertDoesNotThrow(() -> EncryptorKeyValidator.validate(AlgorithmType.AES, "0123456789abcdef0123456789abcdef"));
    }

    @Test
    void sm4RequiresSixteenBytes() {
        assertThrows(IllegalStateException.class, () -> EncryptorKeyValidator.validate(AlgorithmType.SM4, "0123456789abcdef0123456789abcdef"));
        assertDoesNotThrow(() -> EncryptorKeyValidator.validate(AlgorithmType.SM4, "0123456789abcdef"));
    }
}
