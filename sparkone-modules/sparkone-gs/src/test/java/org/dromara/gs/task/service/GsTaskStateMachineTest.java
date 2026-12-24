package org.dromara.gs.task.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.task.GsTaskStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 任务状态机：枚举全部状态组合，覆盖初评、重评、补正及 QC。
 */
@Tag("dev")
@Tag("prod")
class GsTaskStateMachineTest {

    private static final List<String> ALL = List.of(
        GsTaskStatus.UNASSIGNED, GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.SCORING,
        GsTaskStatus.RESCORING, GsTaskStatus.QC, GsTaskStatus.RETURNED, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED);

    private static final Set<String> BEFORE_RELEASE = Set.of(
        GsTaskStatus.UNASSIGNED, GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING,
        GsTaskStatus.SCORING, GsTaskStatus.RESCORING, GsTaskStatus.QC, GsTaskStatus.RETURNED);

    private static final Set<String> WITHDRAWABLE = Set.of(GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING);

    @Test
    void everyCombinationMatchesRules() {
        for (String from : ALL) {
            for (String to : ALL) {
                boolean expected = (GsTaskStatus.CANCELLED.equals(to) && BEFORE_RELEASE.contains(from))
                    || (GsTaskStatus.UNASSIGNED.equals(to) && WITHDRAWABLE.contains(from))
                    || (GsTaskStatus.GATED.equals(to) && GsTaskStatus.UNASSIGNED.equals(from))
                    || (GsTaskStatus.READY.equals(to) && GsTaskStatus.GATED.equals(from))
                    || (GsTaskStatus.DOING.equals(to) && GsTaskStatus.READY.equals(from))
                    || (GsTaskStatus.SCORING.equals(to) && (GsTaskStatus.DOING.equals(from) || GsTaskStatus.RETURNED.equals(from)
                        || GsTaskStatus.QC.equals(from) || GsTaskStatus.RESCORING.equals(from)))
                    || (GsTaskStatus.RESCORING.equals(to) && GsTaskStatus.RETURNED.equals(from))
                    || (GsTaskStatus.QC.equals(to) && (GsTaskStatus.SCORING.equals(from) || GsTaskStatus.RESCORING.equals(from)))
                    || (GsTaskStatus.RETURNED.equals(to) && (GsTaskStatus.SCORING.equals(from)
                        || GsTaskStatus.RESCORING.equals(from) || GsTaskStatus.QC.equals(from)))
                    || (GsTaskStatus.RELEASED.equals(to) && GsTaskStatus.QC.equals(from));
                assertEquals(expected, GsTaskStateMachine.canTransit(from, to), from + " -> " + to);
            }
        }
    }

    @Test
    void transitReturnsTargetOrThrows() {
        assertEquals(GsTaskStatus.UNASSIGNED, GsTaskStateMachine.transit(GsTaskStatus.DOING, GsTaskStatus.UNASSIGNED));
        assertEquals(GsTaskStatus.CANCELLED, GsTaskStateMachine.transit(GsTaskStatus.QC, GsTaskStatus.CANCELLED));
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED));
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.UNASSIGNED, GsTaskStatus.UNASSIGNED));
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.SCORING, GsTaskStatus.UNASSIGNED));
    }

    @Test
    void assignAndOpenTransitions() {
        assertEquals(GsTaskStatus.GATED, GsTaskStateMachine.transit(GsTaskStatus.UNASSIGNED, GsTaskStatus.GATED));
        assertEquals(GsTaskStatus.READY, GsTaskStateMachine.transit(GsTaskStatus.GATED, GsTaskStatus.READY));
        // 不能跳过待准入直接开放
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.UNASSIGNED, GsTaskStatus.READY));
    }

    @Test
    void fillAndSubmitTransitions() {
        assertEquals(GsTaskStatus.DOING, GsTaskStateMachine.transit(GsTaskStatus.READY, GsTaskStatus.DOING));
        assertEquals(GsTaskStatus.SCORING, GsTaskStateMachine.transit(GsTaskStatus.DOING, GsTaskStatus.SCORING));
        assertEquals(GsTaskStatus.SCORING, GsTaskStateMachine.transit(GsTaskStatus.RETURNED, GsTaskStatus.SCORING));
        // 待执行不能直接提交；已提交的不能退回填写中
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.READY, GsTaskStatus.SCORING));
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.SCORING, GsTaskStatus.DOING));
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.GATED, GsTaskStatus.DOING));
    }

    @Test
    void reviewTransitions() {
        assertEquals(GsTaskStatus.QC, GsTaskStateMachine.transit(GsTaskStatus.SCORING, GsTaskStatus.QC));
        assertEquals(GsTaskStatus.SCORING, GsTaskStateMachine.transit(GsTaskStatus.QC, GsTaskStatus.SCORING));
        assertEquals(GsTaskStatus.RETURNED, GsTaskStateMachine.transit(GsTaskStatus.SCORING, GsTaskStatus.RETURNED));
        assertEquals(GsTaskStatus.RETURNED, GsTaskStateMachine.transit(GsTaskStatus.QC, GsTaskStatus.RETURNED));
        assertEquals(GsTaskStatus.RELEASED, GsTaskStateMachine.transit(GsTaskStatus.QC, GsTaskStatus.RELEASED));
        // 评分中不能跳过 QC 直接放行；已放行不能再变
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.SCORING, GsTaskStatus.RELEASED));
        assertThrows(ServiceException.class, () -> GsTaskStateMachine.transit(GsTaskStatus.RELEASED, GsTaskStatus.SCORING));
    }

    @Test
    void unknownOrNullStatusIsIllegal() {
        assertFalse(GsTaskStateMachine.canTransit(null, GsTaskStatus.CANCELLED));
        assertFalse(GsTaskStateMachine.canTransit("bogus", GsTaskStatus.CANCELLED));
        assertFalse(GsTaskStateMachine.canTransit(GsTaskStatus.READY, "bogus"));
    }

    @Test
    void terminalStates() {
        assertTrue(GsTaskStateMachine.isTerminal(GsTaskStatus.RELEASED));
        assertTrue(GsTaskStateMachine.isTerminal(GsTaskStatus.CANCELLED));
        assertFalse(GsTaskStateMachine.isTerminal(GsTaskStatus.QC));
    }
}
