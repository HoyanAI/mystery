package org.dromara.gs.invitation.service;

import org.dromara.gs.task.GsTaskStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 提醒规则：时长取快照、开关、到期判断
 */
@Tag("dev")
@Tag("prod")
class GsReminderPolicyTest {

    private static final long H = 3600_000L;
    private static final Date READY = new Date(1_700_000_000_000L);

    private static Date after(long millis) {
        return new Date(READY.getTime() + millis);
    }

    @Test
    void defaultsWhenNoSnapshot() {
        GsReminderPolicy p = GsReminderPolicy.parse(null);
        assertEquals(new GsReminderPolicy(true, 72, true, 7), p);
        assertEquals(p, GsReminderPolicy.parse("{}"));
    }

    @Test
    void readsDurationsAndSwitchesFromSnapshot() {
        GsReminderPolicy p = GsReminderPolicy.parse(
            "{\"reminderHoursEnabled\":true,\"reminderHours\":24,\"reminderDaysEnabled\":false,\"reminderDays\":3}");
        assertEquals(new GsReminderPolicy(true, 24, false, 3), p);
        assertEquals(24, p.amount("hours"));
        assertEquals(3, p.amount("days"));
    }

    @Test
    void hoursReminderFiresAtBoundaryForReadyTaskOnly() {
        GsReminderPolicy p = new GsReminderPolicy(true, 72, true, 7);
        assertTrue(p.dueKinds(GsTaskStatus.READY, READY, after(72 * H - 1)).isEmpty());
        assertEquals(List.of("hours"), p.dueKinds(GsTaskStatus.READY, READY, after(72 * H)));
        // 已开始（执行中）的任务不再发小时提醒
        assertTrue(p.dueKinds(GsTaskStatus.DOING, READY, after(100 * H)).isEmpty());
    }

    @Test
    void daysReminderForReadyAndDoing() {
        GsReminderPolicy p = new GsReminderPolicy(true, 72, true, 7);
        assertEquals(List.of("hours", "days"), p.dueKinds(GsTaskStatus.READY, READY, after(7 * 24 * H)));
        assertEquals(List.of("days"), p.dueKinds(GsTaskStatus.DOING, READY, after(7 * 24 * H)));
        assertTrue(p.dueKinds(GsTaskStatus.DOING, READY, after(7 * 24 * H - 1)).isEmpty());
    }

    @Test
    void disabledSwitchesAndMissingReadyTimeProduceNothing() {
        assertTrue(new GsReminderPolicy(false, 72, false, 7).dueKinds(GsTaskStatus.READY, READY, after(1000 * H)).isEmpty());
        assertEquals(List.of("days"), new GsReminderPolicy(false, 72, true, 7).dueKinds(GsTaskStatus.READY, READY, after(8 * 24 * H)));
        GsReminderPolicy p = new GsReminderPolicy(true, 72, true, 7);
        assertTrue(p.dueKinds(GsTaskStatus.READY, null, after(1000 * H)).isEmpty());
        assertTrue(p.dueKinds(GsTaskStatus.UNASSIGNED, READY, after(1000 * H)).isEmpty());
        assertTrue(p.dueKinds(GsTaskStatus.GATED, READY, after(1000 * H)).isEmpty());
    }
}
