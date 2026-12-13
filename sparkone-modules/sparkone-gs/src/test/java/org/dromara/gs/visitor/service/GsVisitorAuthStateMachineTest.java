package org.dromara.gs.visitor.service;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 认证状态机：4 种状态两两组合（含自身）共 16 种转移，只有 4 种合法
 */
@Tag("dev")
@Tag("prod")
class GsVisitorAuthStateMachineTest {

    private static final List<String> STATES = List.of("registered", "pending", "verified", "rejected");
    private static final Set<String> LEGAL = Set.of(
        "registered->pending", "rejected->pending", "pending->verified", "pending->rejected");

    @Test
    void legalTransitionsPass() {
        for (String legal : LEGAL) {
            String[] p = legal.split("->");
            assertEquals(p[1], GsVisitorAuthStateMachine.transit(p[0], p[1]));
        }
    }

    @Test
    void allOtherTransitionsRejected() {
        for (String from : STATES) {
            for (String to : STATES) {
                if (!LEGAL.contains(from + "->" + to)) {
                    assertThrows(ServiceException.class, () -> GsVisitorAuthStateMachine.transit(from, to), from + "->" + to);
                }
            }
        }
    }

    @Test
    void unknownStatesRejected() {
        assertThrows(ServiceException.class, () -> GsVisitorAuthStateMachine.transit(null, "pending"));
        assertThrows(ServiceException.class, () -> GsVisitorAuthStateMachine.transit("registered", "unknown"));
        assertThrows(ServiceException.class, () -> GsVisitorAuthStateMachine.transit("unknown", "pending"));
    }
}
