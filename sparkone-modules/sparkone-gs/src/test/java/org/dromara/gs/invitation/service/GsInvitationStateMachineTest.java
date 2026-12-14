package org.dromara.gs.invitation.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 邀请状态机：枚举全部 7x7 组合
 */
@Tag("dev")
@Tag("prod")
class GsInvitationStateMachineTest {

    private static final List<String> ALL = List.of(
        GsInvitationStatus.SENT, GsInvitationStatus.ACCEPTED, GsInvitationStatus.REJECTED, GsInvitationStatus.EXPIRED,
        GsInvitationStatus.REVOKED, GsInvitationStatus.SELECTED, GsInvitationStatus.UNSELECTED);

    private static final Map<String, Set<String>> LEGAL = Map.of(
        GsInvitationStatus.SENT, Set.of(GsInvitationStatus.ACCEPTED, GsInvitationStatus.REJECTED,
            GsInvitationStatus.EXPIRED, GsInvitationStatus.REVOKED, GsInvitationStatus.UNSELECTED),
        GsInvitationStatus.ACCEPTED, Set.of(GsInvitationStatus.SELECTED, GsInvitationStatus.UNSELECTED, GsInvitationStatus.REVOKED),
        GsInvitationStatus.SELECTED, Set.of(GsInvitationStatus.REVOKED));

    @Test
    void everyCombinationMatchesRules() {
        for (String from : ALL) {
            for (String to : ALL) {
                boolean expected = LEGAL.getOrDefault(from, Set.of()).contains(to);
                assertEquals(expected, GsInvitationStateMachine.canTransit(from, to), from + " -> " + to);
            }
        }
    }

    @Test
    void transitReturnsTargetOrThrows() {
        assertEquals(GsInvitationStatus.ACCEPTED, GsInvitationStateMachine.transit(GsInvitationStatus.SENT, GsInvitationStatus.ACCEPTED));
        assertThrows(ServiceException.class, () -> GsInvitationStateMachine.transit(GsInvitationStatus.EXPIRED, GsInvitationStatus.ACCEPTED));
        // 没有响应的邀请不能直接选中
        assertThrows(ServiceException.class, () -> GsInvitationStateMachine.transit(GsInvitationStatus.SENT, GsInvitationStatus.SELECTED));
        assertThrows(ServiceException.class, () -> GsInvitationStateMachine.transit(GsInvitationStatus.SELECTED, GsInvitationStatus.UNSELECTED));
    }

    @Test
    void unknownOrNullIsIllegal() {
        assertFalse(GsInvitationStateMachine.canTransit(null, GsInvitationStatus.REVOKED));
        assertFalse(GsInvitationStateMachine.canTransit("bogus", GsInvitationStatus.REVOKED));
        assertFalse(GsInvitationStateMachine.canTransit(GsInvitationStatus.SENT, "bogus"));
    }

    @Test
    void manualRevokeOnlyForSentAndAccepted() {
        for (String s : ALL) {
            boolean expected = GsInvitationStatus.SENT.equals(s) || GsInvitationStatus.ACCEPTED.equals(s);
            assertEquals(expected, GsInvitationStateMachine.canManualRevoke(s), s);
        }
    }

    @Test
    void activeStatusesMatchPartialUniqueIndex() {
        assertEquals(Set.of("sent", "accepted", "selected"), Set.copyOf(GsInvitationStatus.ACTIVE));
        assertTrue(GsInvitationStatus.ACTIVE.containsAll(GsInvitationStatus.OPEN));
    }
}
