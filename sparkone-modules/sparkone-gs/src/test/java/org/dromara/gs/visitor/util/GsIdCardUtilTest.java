package org.dromara.gs.visitor.util;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 身份证号规范化与 HMAC
 */
@Tag("dev")
@Tag("prod")
class GsIdCardUtilTest {

    private static final String KEY = "0123456789abcdef";
    /** 校验位为 X 的合法号码 */
    private static final String ID_X = "11010519491231002X";

    @Test
    void normalizeTrimsAndUppercases() {
        assertEquals(ID_X, GsIdCardUtil.normalize("  11010519491231002x \t"));
        assertEquals(ID_X, GsIdCardUtil.normalize("110105 19491231 002x"));
        assertNull(GsIdCardUtil.normalize(null));
    }

    @Test
    void sameNumberSameHash() {
        String h = GsIdCardUtil.hash(KEY, ID_X);
        assertEquals(h, GsIdCardUtil.hash(KEY, "11010519491231002x"));
        assertEquals(h, GsIdCardUtil.hash(KEY, "  11010519491231002X  "));
        assertEquals(64, h.length());
    }

    @Test
    void differentNumberOrKeyDifferentHash() {
        assertNotEquals(GsIdCardUtil.hash(KEY, ID_X), GsIdCardUtil.hash(KEY, "110105194912310021"));
        assertNotEquals(GsIdCardUtil.hash(KEY, ID_X), GsIdCardUtil.hash("fedcba9876543210", ID_X));
    }

    @Test
    void validation() {
        assertTrue(GsIdCardUtil.isValid(ID_X));
        assertTrue(GsIdCardUtil.isValid(" 11010519491231002x "));
        assertFalse(GsIdCardUtil.isValid("110105194912310020"));
        assertFalse(GsIdCardUtil.isValid("12345"));
        assertFalse(GsIdCardUtil.isValid(null));
    }
}
