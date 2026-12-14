package org.dromara.gs.round.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.round.GsRoundStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 轮次状态机：只有 draft、running、closing、finished 顺序前进合法
 */
@Tag("dev")
@Tag("prod")
class GsRoundStateMachineTest {

    private static final List<String> ALL = List.of(
        GsRoundStatus.DRAFT, GsRoundStatus.RUNNING, GsRoundStatus.CLOSING, GsRoundStatus.FINISHED);

    @Test
    void onlySequentialForwardIsLegal() {
        for (int i = 0; i < ALL.size(); i++) {
            for (int j = 0; j < ALL.size(); j++) {
                assertEquals(j == i + 1, GsRoundStateMachine.canTransit(ALL.get(i), ALL.get(j)), ALL.get(i) + " -> " + ALL.get(j));
            }
        }
    }

    @Test
    void transitThrowsOnIllegal() {
        assertEquals(GsRoundStatus.RUNNING, GsRoundStateMachine.transit(GsRoundStatus.DRAFT, GsRoundStatus.RUNNING));
        assertThrows(ServiceException.class, () -> GsRoundStateMachine.transit(GsRoundStatus.RUNNING, GsRoundStatus.RUNNING));
        assertThrows(ServiceException.class, () -> GsRoundStateMachine.transit(GsRoundStatus.DRAFT, GsRoundStatus.FINISHED));
        assertFalse(GsRoundStateMachine.canTransit(null, GsRoundStatus.RUNNING));
    }
}
