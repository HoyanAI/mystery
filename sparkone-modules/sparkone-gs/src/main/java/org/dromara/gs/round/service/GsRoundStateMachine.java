package org.dromara.gs.round.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.round.GsRoundStatus;

import java.util.Map;
import java.util.Set;

/**
 * 轮次状态机。所有修改 gs_round.status 的地方都必须先经过 {@link #transit}。
 * <pre>
 * draft   -> running   发布
 * running -> closing   进入收尾
 * closing -> finished  完结
 * </pre>
 *
 * @author jin
 */
public final class GsRoundStateMachine {

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
        GsRoundStatus.DRAFT, Set.of(GsRoundStatus.RUNNING),
        GsRoundStatus.RUNNING, Set.of(GsRoundStatus.CLOSING),
        GsRoundStatus.CLOSING, Set.of(GsRoundStatus.FINISHED),
        GsRoundStatus.FINISHED, Set.of()
    );

    private GsRoundStateMachine() {
    }

    /**
     * 校验转移，允许时返回目标状态，否则抛业务异常
     */
    public static String transit(String current, String target) {
        if (!canTransit(current, target)) {
            throw new ServiceException("当前轮次状态不允许该操作");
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
}
