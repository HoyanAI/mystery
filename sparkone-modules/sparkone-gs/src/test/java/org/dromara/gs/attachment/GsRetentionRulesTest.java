package org.dromara.gs.attachment;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 附件保存期限的时间判断
 */
@Tag("dev")
@Tag("prod")
class GsRetentionRulesTest {

    private static Date at(int y, int m, int d) {
        return Date.from(LocalDateTime.of(y, m, d, 12, 0).atZone(ZoneId.systemDefault()).toInstant());
    }

    @Test
    void monthsDefaultsToSix() {
        assertEquals(6, GsRetentionRules.monthsOrDefault(null));
        assertEquals(6, GsRetentionRules.monthsOrDefault(0));
        assertEquals(6, GsRetentionRules.monthsOrDefault(-3));
        assertEquals(12, GsRetentionRules.monthsOrDefault(12));
    }

    @Test
    void cutoffAndExpiry() {
        Date now = at(2026, 12, 14);
        Date cutoff = GsRetentionRules.cutoffByMonths(now, 6);
        assertEquals(at(2026, 6, 14), cutoff);
        // 恰好满 6 个月算满期；差一天不算
        assertTrue(GsRetentionRules.expired(at(2026, 6, 14), cutoff));
        assertTrue(GsRetentionRules.expired(at(2026, 1, 1), cutoff));
        assertFalse(GsRetentionRules.expired(at(2026, 6, 15), cutoff));
        assertFalse(GsRetentionRules.expired(null, cutoff));
    }

    @Test
    void cutoffByDaysForDevTesting() {
        Date now = at(2026, 12, 14);
        assertEquals(now, GsRetentionRules.cutoffByDays(now, 0));
        assertEquals(at(2026, 12, 11), GsRetentionRules.cutoffByDays(now, 3));
        assertEquals(now, GsRetentionRules.cutoffByDays(now, -5));
    }
}
