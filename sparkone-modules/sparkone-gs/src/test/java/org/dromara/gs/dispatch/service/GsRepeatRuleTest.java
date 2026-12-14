package org.dromara.gs.dispatch.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * “N 个月内做过本项目”的重复限制判断
 */
@Tag("dev")
@Tag("prod")
class GsRepeatRuleTest {

    private static Date at(int year, int month, int day) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, day, 12, 0, 0);
        return c.getTime();
    }

    @Test
    void cutoffIsMonthsBeforeNow() {
        assertEquals(at(2026, 6, 14), GsRepeatRule.cutoff(at(2026, 12, 14), 6));
        assertEquals(at(2025, 12, 14), GsRepeatRule.cutoff(at(2026, 12, 14), 12));
    }

    @Test
    void zeroOrNegativeMeansNoLimit() {
        assertNull(GsRepeatRule.cutoff(new Date(), 0));
        assertFalse(GsRepeatRule.blocked(0, true));
        assertFalse(GsRepeatRule.blocked(-1, true));
    }

    @Test
    void blockedOnlyWhenLimitedAndAssignmentInWindow() {
        assertTrue(GsRepeatRule.blocked(6, true));
        assertFalse(GsRepeatRule.blocked(6, false));
    }

    @Test
    void windowBoundaryIsInclusive() {
        Date cutoff = at(2026, 6, 14);
        assertTrue(GsRepeatRule.inWindow(cutoff, cutoff));
        assertTrue(GsRepeatRule.inWindow(at(2026, 6, 15), cutoff));
        assertFalse(GsRepeatRule.inWindow(at(2026, 6, 13), cutoff));
        assertFalse(GsRepeatRule.inWindow(null, cutoff));
        assertFalse(GsRepeatRule.inWindow(at(2026, 6, 15), null));
    }

    @Test
    void reasonMentionsMonths() {
        assertTrue(GsRepeatRule.reason(6).contains("6"));
    }
}
