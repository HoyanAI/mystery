package org.dromara.gs.appeal;

import org.dromara.common.core.exception.ServiceException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 申诉工单状态机（纯函数，不依赖 Spring 与数据库）。
 * <pre>
 * submitted --ACCEPT--> ops_checking --CHECK--> pending_am --REJECT--> rejected
 *                                                          --ADJUST--> adjusted
 * submitted / ops_checking --WITHDRAW(客户)--> closed
 * rejected / adjusted      --CONFIRM(客户)---> closed
 * 任何未关闭状态           --CLOSE(员工)-----> closed
 * </pre>
 *
 * @author jin
 */
public final class GsAppealStateMachine {

    /** 操作 */
    public enum Action {
        ACCEPT, CHECK, REJECT, ADJUST, WITHDRAW, CONFIRM, CLOSE
    }

    /** 操作人身份 */
    public enum Actor {
        CUSTOMER, STAFF
    }

    private static final Map<Action, Map<String, String>> TRANSITIONS = Map.of(
        Action.ACCEPT, Map.of(GsAppealStatus.SUBMITTED, GsAppealStatus.OPS_CHECKING),
        Action.CHECK, Map.of(GsAppealStatus.OPS_CHECKING, GsAppealStatus.PENDING_AM),
        Action.REJECT, Map.of(GsAppealStatus.PENDING_AM, GsAppealStatus.REJECTED),
        Action.ADJUST, Map.of(GsAppealStatus.PENDING_AM, GsAppealStatus.ADJUSTED),
        Action.WITHDRAW, Map.of(GsAppealStatus.SUBMITTED, GsAppealStatus.CLOSED, GsAppealStatus.OPS_CHECKING, GsAppealStatus.CLOSED),
        Action.CONFIRM, Map.of(GsAppealStatus.REJECTED, GsAppealStatus.CLOSED, GsAppealStatus.ADJUSTED, GsAppealStatus.CLOSED),
        Action.CLOSE, Map.of(GsAppealStatus.SUBMITTED, GsAppealStatus.CLOSED, GsAppealStatus.OPS_CHECKING, GsAppealStatus.CLOSED,
            GsAppealStatus.PENDING_AM, GsAppealStatus.CLOSED, GsAppealStatus.REJECTED, GsAppealStatus.CLOSED,
            GsAppealStatus.ADJUSTED, GsAppealStatus.CLOSED));

    private GsAppealStateMachine() {
    }

    /** 该操作由谁执行 */
    public static Actor actorOf(Action action) {
        return action == Action.WITHDRAW || action == Action.CONFIRM ? Actor.CUSTOMER : Actor.STAFF;
    }

    /** 当前状态下执行该操作后的状态；不允许返回 null */
    public static String next(String status, Action action) {
        Map<String, String> m = TRANSITIONS.get(action);
        return m == null || status == null ? null : m.get(status);
    }

    /** 是否未关闭 */
    public static boolean isOpen(String status) {
        return status != null && GsAppealStatus.OPEN.contains(status);
    }

    /**
     * 校验身份与状态，返回目标状态。身份不符、状态不允许都报错
     */
    public static String require(String status, Action action, Actor actor) {
        if (actorOf(action) != actor) {
            throw new ServiceException(actor == Actor.CUSTOMER ? "仅员工可以执行该操作" : "仅客户账号可以执行该操作");
        }
        String to = next(status, action);
        if (to == null) {
            throw new ServiceException("当前状态不允许该操作，请刷新");
        }
        return to;
    }

    /** 该身份在当前状态下可以执行的操作（供前端决定显示哪些按钮，权限另算） */
    public static List<Action> allowed(String status, Actor actor) {
        List<Action> r = new ArrayList<>();
        for (Action a : Action.values()) {
            if (actorOf(a) == actor && next(status, a) != null) {
                r.add(a);
            }
        }
        return r;
    }
}
