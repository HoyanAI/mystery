package org.dromara.gs.appeal;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 窗口计算与能否申诉的原因
 */
@Tag("dev")
@Tag("prod")
class GsAppealRulesTest {

    private static Date at(int y, int m, int d, int h, int min) {
        return Date.from(LocalDateTime.of(y, m, d, h, min).atZone(ZoneId.systemDefault()).toInstant());
    }

    @Test
    void windowDaysFromSnapshotOrDefault() {
        assertEquals(7, GsAppealRules.windowDaysOf(null));
        assertEquals(7, GsAppealRules.windowDaysOf(""));
        assertEquals(7, GsAppealRules.windowDaysOf("{}"));
        assertEquals(7, GsAppealRules.windowDaysOf("{\"appealWindowDays\":\"x\"}"));
        assertEquals(7, GsAppealRules.windowDaysOf("{\"appealWindowDays\":-1}"));
        assertEquals(3, GsAppealRules.windowDaysOf("{\"appealWindowDays\":3,\"passLine\":80}"));
        assertEquals(0, GsAppealRules.windowDaysOf("{\"appealWindowDays\":0}"));
        assertEquals(30, GsAppealRules.windowDaysOf("{\"appealWindowDays\":30}"));
    }

    @Test
    void windowEndIsReleasedPlusDays() {
        Date released = at(2026, 12, 1, 10, 30);
        assertEquals(at(2026, 12, 8, 10, 30), GsAppealRules.windowEnd(released, 7));
        assertEquals(at(2026, 12, 1, 10, 30), GsAppealRules.windowEnd(released, 0));
        assertEquals(at(2027, 1, 5, 10, 30), GsAppealRules.windowEnd(released, 35));
        assertNull(GsAppealRules.windowEnd(null, 7));
    }

    @Test
    void windowBoundaryIsInclusive() {
        Date end = at(2026, 12, 8, 10, 30);
        assertTrue(GsAppealRules.inWindow(end, at(2026, 12, 8, 10, 29)));
        assertTrue(GsAppealRules.inWindow(end, end));
        assertFalse(GsAppealRules.inWindow(end, new Date(end.getTime() + 1)));
        assertFalse(GsAppealRules.inWindow(null, end));
    }

    @Test
    void reasonOrderStaffPermissionOpenWindow() {
        Date end = at(2026, 12, 8, 10, 30);
        Date in = at(2026, 12, 2, 0, 0);
        Date out = at(2026, 12, 9, 0, 0);
        assertNull(GsAppealRules.cannotAppealReason(false, true, false, end, in));
        // 员工优先于一切
        assertEquals("仅客户账号可以发起申诉", GsAppealRules.cannotAppealReason(true, true, false, end, in));
        assertEquals("仅客户账号可以发起申诉", GsAppealRules.cannotAppealReason(true, false, true, end, out));
        assertEquals("没有发起申诉的权限", GsAppealRules.cannotAppealReason(false, false, true, end, out));
        assertEquals("该报告已有未关闭的申诉", GsAppealRules.cannotAppealReason(false, true, true, end, out));
        assertEquals("已超过申诉期", GsAppealRules.cannotAppealReason(false, true, false, end, out));
        assertEquals("报告尚未放行", GsAppealRules.cannotAppealReason(false, true, false, null, in));
    }

    @Test
    void textValidation() {
        assertEquals("abc", GsAppealRules.requireText("  abc ", "内容", 10));
        assertThrows(ServiceException.class, () -> GsAppealRules.requireText("   ", "内容", 10));
        assertThrows(ServiceException.class, () -> GsAppealRules.requireText(null, "内容", 10));
        assertEquals("a".repeat(2000), GsAppealRules.requireText("a".repeat(2000), "内容", 2000));
        assertThrows(ServiceException.class, () -> GsAppealRules.requireText("a".repeat(2001), "内容", 2000));
        assertNull(GsAppealRules.optionalText("  ", "备注", 5));
        assertEquals("ok", GsAppealRules.optionalText(" ok ", "备注", 5));
        assertThrows(ServiceException.class, () -> GsAppealRules.optionalText("123456", "备注", 5));
    }
}
