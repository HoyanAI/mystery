package org.dromara.gs.round;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 轮次完结前置条件
 */
@Tag("dev")
@Tag("prod")
class GsRoundFinishRulesTest {

    private static Date at(int day, int hour) {
        return Date.from(LocalDateTime.of(2026, 12, day, hour, 0).atZone(ZoneId.systemDefault()).toInstant());
    }

    @Test
    void allSatisfied() {
        // 12-01 10:00 放行，窗口 7 天，截止 12-08 10:00，12-08 10:01 起可以完结
        assertTrue(GsRoundFinishRules.blockers(0, 0, at(1, 10), 7, at(9, 0)).isEmpty());
    }

    @Test
    void noReleasedTaskHasNoWindow() {
        assertTrue(GsRoundFinishRules.blockers(0, 0, null, 7, at(2, 0)).isEmpty());
    }

    @Test
    void windowNotPassedBlocks() {
        List<String> b = GsRoundFinishRules.blockers(0, 0, at(1, 10), 7, at(5, 0));
        assertEquals(1, b.size());
        assertTrue(b.get(0).startsWith("申诉窗口未过"));
        // 截止当刻仍在窗口内，不能完结；之后才可以
        assertEquals(1, GsRoundFinishRules.blockers(0, 0, at(1, 10), 7, at(8, 10)).size());
        assertTrue(GsRoundFinishRules.blockers(0, 0, at(1, 10), 7, at(8, 11)).isEmpty());
    }

    @Test
    void zeroWindowDaysPassesRightAfterRelease() {
        assertTrue(GsRoundFinishRules.blockers(0, 0, at(1, 10), 0, at(1, 11)).isEmpty());
    }

    @Test
    void listsEveryReason() {
        List<String> b = GsRoundFinishRules.blockers(2, 1, at(1, 10), 7, at(2, 0));
        assertEquals(3, b.size());
        assertEquals("还有 2 个任务未放行或取消", b.get(0));
        assertEquals("还有 1 个未关闭的申诉", b.get(1));
        String m = GsRoundFinishRules.message(b);
        String[] lines = m.split("\n");
        assertEquals(4, lines.length);
        assertEquals("不能完结：", lines[0]);
        assertEquals("1、还有 2 个任务未放行或取消", lines[1]);
        assertEquals("2、还有 1 个未关闭的申诉", lines[2]);
        assertTrue(lines[3].startsWith("3、申诉窗口未过"));
    }

    @Test
    void singleReasonMessageKeepsOldWording() {
        assertEquals("还有 3 个任务未放行或取消，不能完结",
            GsRoundFinishRules.message(GsRoundFinishRules.blockers(3, 0, null, 7, at(2, 0))));
    }
}
