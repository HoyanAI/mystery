package org.dromara.gs.appeal;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.appeal.GsAppealStateMachine.Action;
import org.dromara.gs.appeal.GsAppealStateMachine.Actor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 状态机：6 个状态 × 7 个操作全组合，合法转移与身份
 */
@Tag("dev")
@Tag("prod")
class GsAppealStateMachineTest {

    private static final List<String> STATUSES = List.of("submitted", "ops_checking", "pending_am", "rejected", "adjusted", "closed");

    /** 期望的全部合法转移：操作 -> (当前状态 -> 目标状态) */
    private static final Map<Action, Map<String, String>> LEGAL = Map.of(
        Action.ACCEPT, Map.of("submitted", "ops_checking"),
        Action.CHECK, Map.of("ops_checking", "pending_am"),
        Action.REJECT, Map.of("pending_am", "rejected"),
        Action.ADJUST, Map.of("pending_am", "adjusted"),
        Action.WITHDRAW, Map.of("submitted", "closed", "ops_checking", "closed"),
        Action.CONFIRM, Map.of("rejected", "closed", "adjusted", "closed"),
        Action.CLOSE, Map.of("submitted", "closed", "ops_checking", "closed", "pending_am", "closed",
            "rejected", "closed", "adjusted", "closed"));

    @Test
    void everyStatusActionCombination() {
        int legal = 0;
        for (Action a : Action.values()) {
            for (String s : STATUSES) {
                String expected = LEGAL.get(a).get(s);
                assertEquals(expected, GsAppealStateMachine.next(s, a), s + " + " + a);
                if (expected != null) {
                    legal++;
                }
            }
        }
        assertEquals(1 + 1 + 1 + 1 + 2 + 2 + 5, legal);
    }

    @Test
    void closedIsTerminal() {
        for (Action a : Action.values()) {
            assertNull(GsAppealStateMachine.next("closed", a), a.name());
        }
        assertFalse(GsAppealStateMachine.isOpen("closed"));
        assertFalse(GsAppealStateMachine.isOpen(null));
        assertFalse(GsAppealStateMachine.isOpen("unknown"));
        for (String s : STATUSES.subList(0, 5)) {
            assertTrue(GsAppealStateMachine.isOpen(s), s);
        }
    }

    @Test
    void unknownStatusOrNull() {
        for (Action a : Action.values()) {
            assertNull(GsAppealStateMachine.next("nope", a));
            assertNull(GsAppealStateMachine.next(null, a));
        }
    }

    @Test
    void actorsOfActions() {
        assertEquals(Actor.CUSTOMER, GsAppealStateMachine.actorOf(Action.WITHDRAW));
        assertEquals(Actor.CUSTOMER, GsAppealStateMachine.actorOf(Action.CONFIRM));
        for (Action a : List.of(Action.ACCEPT, Action.CHECK, Action.REJECT, Action.ADJUST, Action.CLOSE)) {
            assertEquals(Actor.STAFF, GsAppealStateMachine.actorOf(a), a.name());
        }
    }

    @Test
    void requireChecksActorThenStatus() {
        assertEquals("ops_checking", GsAppealStateMachine.require("submitted", Action.ACCEPT, Actor.STAFF));
        // 客户不能做员工操作，员工不能做客户操作
        for (Action a : List.of(Action.ACCEPT, Action.CHECK, Action.REJECT, Action.ADJUST, Action.CLOSE)) {
            ServiceException e = assertThrows(ServiceException.class, () -> GsAppealStateMachine.require("pending_am", a, Actor.CUSTOMER));
            assertEquals("仅员工可以执行该操作", e.getMessage());
        }
        for (Action a : List.of(Action.WITHDRAW, Action.CONFIRM)) {
            ServiceException e = assertThrows(ServiceException.class, () -> GsAppealStateMachine.require("submitted", a, Actor.STAFF));
            assertEquals("仅客户账号可以执行该操作", e.getMessage());
        }
        // 非法转移
        assertThrows(ServiceException.class, () -> GsAppealStateMachine.require("submitted", Action.CHECK, Actor.STAFF));
        assertThrows(ServiceException.class, () -> GsAppealStateMachine.require("ops_checking", Action.CONFIRM, Actor.CUSTOMER));
        assertThrows(ServiceException.class, () -> GsAppealStateMachine.require("pending_am", Action.WITHDRAW, Actor.CUSTOMER));
        assertThrows(ServiceException.class, () -> GsAppealStateMachine.require("closed", Action.CLOSE, Actor.STAFF));
    }

    @Test
    void fullPaths() {
        // 提交 → 受理 → 核查 → 改分 → 确认结案
        String s = "submitted";
        s = GsAppealStateMachine.require(s, Action.ACCEPT, Actor.STAFF);
        s = GsAppealStateMachine.require(s, Action.CHECK, Actor.STAFF);
        s = GsAppealStateMachine.require(s, Action.ADJUST, Actor.STAFF);
        assertEquals("adjusted", s);
        assertEquals("closed", GsAppealStateMachine.require(s, Action.CONFIRM, Actor.CUSTOMER));
        // 驳回
        s = GsAppealStateMachine.require("pending_am", Action.REJECT, Actor.STAFF);
        assertEquals("closed", GsAppealStateMachine.require(s, Action.CONFIRM, Actor.CUSTOMER));
        // 撤回与员工关闭
        assertEquals("closed", GsAppealStateMachine.require("submitted", Action.WITHDRAW, Actor.CUSTOMER));
        assertEquals("closed", GsAppealStateMachine.require("pending_am", Action.CLOSE, Actor.STAFF));
    }

    @Test
    void allowedActionsPerActor() {
        assertEquals(List.of(Action.WITHDRAW), GsAppealStateMachine.allowed("submitted", Actor.CUSTOMER));
        assertEquals(List.of(Action.ACCEPT, Action.CLOSE), GsAppealStateMachine.allowed("submitted", Actor.STAFF));
        assertEquals(List.of(Action.REJECT, Action.ADJUST, Action.CLOSE), GsAppealStateMachine.allowed("pending_am", Actor.STAFF));
        assertEquals(List.of(), GsAppealStateMachine.allowed("pending_am", Actor.CUSTOMER));
        assertEquals(List.of(Action.CONFIRM), GsAppealStateMachine.allowed("adjusted", Actor.CUSTOMER));
        assertEquals(List.of(), GsAppealStateMachine.allowed("closed", Actor.STAFF));
        assertEquals(List.of(), GsAppealStateMachine.allowed("closed", Actor.CUSTOMER));
    }
}
