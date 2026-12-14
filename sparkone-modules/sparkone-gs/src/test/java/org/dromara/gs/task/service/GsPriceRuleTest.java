package org.dromara.gs.task.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 调价比例边界
 */
@Tag("dev")
@Tag("prod")
class GsPriceRuleTest {

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    @Test
    void equalToRatioIsDirect() {
        assertFalse(GsPriceRule.needApproval(d("100.00"), d("130.00"), d("30")));
    }

    @Test
    void slightlyOverRatioNeedsApproval() {
        assertTrue(GsPriceRule.needApproval(d("100.00"), d("130.01"), d("30")));
        // 浮点会出错的场景：0.1 的 30% 上调
        assertFalse(GsPriceRule.needApproval(d("0.10"), d("0.13"), d("30")));
        assertTrue(GsPriceRule.needApproval(d("0.10"), d("0.14"), d("30")));
    }

    @Test
    void downwardOrUnchangedIsDirect() {
        assertFalse(GsPriceRule.needApproval(d("100.00"), d("100.00"), d("30")));
        assertFalse(GsPriceRule.needApproval(d("100.00"), d("50.00"), d("30")));
        assertFalse(GsPriceRule.needApproval(d("100.00"), d("0.00"), d("0")));
    }

    @Test
    void zeroBaseExceedsRatio() {
        assertTrue(GsPriceRule.needApproval(d("0.00"), d("0.01"), d("1000")));
        assertFalse(GsPriceRule.needApproval(d("0.00"), d("0.00"), d("30")));
        assertNull(GsPriceRule.ratio(d("0.00"), d("10.00")));
    }

    @Test
    void zeroRatioMeansAnyIncreaseNeedsApproval() {
        assertTrue(GsPriceRule.needApproval(d("100.00"), d("100.01"), d("0")));
    }

    @Test
    void ratioIsRoundedToTwoDecimals() {
        assertEquals(d("30.00"), GsPriceRule.ratio(d("100.00"), d("130.00")));
        assertEquals(d("33.33"), GsPriceRule.ratio(d("30.00"), d("40.00")));
        assertEquals(d("-50.00"), GsPriceRule.ratio(d("100.00"), d("50.00")));
    }
}
