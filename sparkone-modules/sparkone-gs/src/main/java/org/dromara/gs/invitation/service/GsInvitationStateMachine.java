package org.dromara.gs.invitation.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.invitation.GsInvitationStatus;

import java.util.Map;
import java.util.Set;

/**
 * 邀请状态机。所有修改 gs_invitation.status 的地方都必须先经过 {@link #transit}：
 * <pre>
 * sent     -> accepted | rejected | expired | revoked | unselected
 * accepted -> selected | unselected | revoked
 * selected -> revoked      任务撤回或取消，承接关系解除
 * rejected、expired、revoked、unselected 为终态
 * </pre>
 *
 * @author jin
 */
public final class GsInvitationStateMachine {

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
        GsInvitationStatus.SENT, Set.of(GsInvitationStatus.ACCEPTED, GsInvitationStatus.REJECTED,
            GsInvitationStatus.EXPIRED, GsInvitationStatus.REVOKED, GsInvitationStatus.UNSELECTED),
        GsInvitationStatus.ACCEPTED, Set.of(GsInvitationStatus.SELECTED, GsInvitationStatus.UNSELECTED,
            GsInvitationStatus.REVOKED),
        GsInvitationStatus.SELECTED, Set.of(GsInvitationStatus.REVOKED),
        GsInvitationStatus.REJECTED, Set.of(),
        GsInvitationStatus.EXPIRED, Set.of(),
        GsInvitationStatus.REVOKED, Set.of(),
        GsInvitationStatus.UNSELECTED, Set.of()
    );

    private GsInvitationStateMachine() {
    }

    /**
     * 校验转移，允许时返回目标状态，否则抛业务异常
     */
    public static String transit(String current, String target) {
        if (!canTransit(current, target)) {
            throw new ServiceException("当前邀请状态不允许该操作");
        }
        return target;
    }

    /**
     * 转移是否允许
     */
    public static boolean canTransit(String current, String target) {
        Set<String> allowed = current == null ? null : TRANSITIONS.get(current);
        return allowed != null && allowed.contains(target);
    }

    /**
     * 前台手工撤销只允许 sent、accepted（已选中的通过撤回任务解除）
     */
    public static boolean canManualRevoke(String current) {
        return GsInvitationStatus.OPEN.contains(current);
    }
}
