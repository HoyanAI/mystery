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
 * 任务状态机：枚举全部 9x9 组合，只有撤回与取消两类转移合法
 */
@Tag("dev")
@Tag("prod")
class GsTaskStateMachineTest {

    private static final List<String> ALL = List.of(
        GsTaskStatus.UNASSIGNED, GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.SCORING,
        GsTaskStatus.QC, GsTaskStatus.RETURNED, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED);

    private static final Set<String> BEFORE_RELEASE = Set.of(
        GsTaskStatus.UNASSIGNED, GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING,
        GsTaskStatus.SCORING, GsTaskStatus.QC, GsTaskStatus.RETURNED);

    private static final Set<String> WITHDRAWABLE = Set.of(GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING);

    @Test
    void everyCombinationMatchesRules() {
        for (String from : ALL) {
            for (String to : ALL) {
                boolean expected = (GsTaskStatus.CANCELLED.equals(to) && BEFORE_RELEASE.contains(from))
                    || (GsTaskStatus.UNASSIGNED.equals(to) && WITHDRAWABLE.contains(from));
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
