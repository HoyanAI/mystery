package org.dromara.gs.task.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.task.GsTaskStatus;

import java.util.Map;
import java.util.Set;

/**
 * 单店任务状态机。所有修改 gs_task.status 的地方都必须先经过 {@link #transit}。
 * 已实现的转移：
 * <pre>
 * unassigned -> gated     确认承接人（B8）
 * gated -> ready          开放问卷（B8）
 * ready -> doing         访问员第一次保存作答或初始化附件（B9）
 * doing | returned -> scoring  首次提交或 QC 直接退给访问员后重交
 * returned -> rescoring  CK 退给访问员后补正重交
 * rescoring -> scoring   重评通过后还有其他非 QC 审核步骤
 * scoring | rescoring -> qc  通过后进入 QC 步骤
 * qc -> scoring          退回到较早的审核步骤（B10）
 * scoring | rescoring | qc -> returned  退回访问员补正
 * qc -> released         QC 放行（B10）
 * gated | ready | doing -> unassigned  撤回（承接人清空）
 * 放行前任一状态          -> cancelled   取消
 * </pre>
 *
 * @author jin
 */
public final class GsTaskStateMachine {

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
        GsTaskStatus.UNASSIGNED, Set.of(GsTaskStatus.GATED, GsTaskStatus.CANCELLED),
        GsTaskStatus.GATED, Set.of(GsTaskStatus.READY, GsTaskStatus.UNASSIGNED, GsTaskStatus.CANCELLED),
        GsTaskStatus.READY, Set.of(GsTaskStatus.DOING, GsTaskStatus.UNASSIGNED, GsTaskStatus.CANCELLED),
        GsTaskStatus.DOING, Set.of(GsTaskStatus.SCORING, GsTaskStatus.UNASSIGNED, GsTaskStatus.CANCELLED),
        GsTaskStatus.SCORING, Set.of(GsTaskStatus.QC, GsTaskStatus.RETURNED, GsTaskStatus.CANCELLED),
        GsTaskStatus.RESCORING, Set.of(GsTaskStatus.SCORING, GsTaskStatus.QC, GsTaskStatus.RETURNED, GsTaskStatus.CANCELLED),
        GsTaskStatus.QC, Set.of(GsTaskStatus.SCORING, GsTaskStatus.RETURNED, GsTaskStatus.RELEASED, GsTaskStatus.CANCELLED),
        GsTaskStatus.RETURNED, Set.of(GsTaskStatus.SCORING, GsTaskStatus.RESCORING, GsTaskStatus.CANCELLED),
        GsTaskStatus.RELEASED, Set.of(),
        GsTaskStatus.CANCELLED, Set.of()
    );

    private GsTaskStateMachine() {
    }

    /**
     * 校验转移，允许时返回目标状态，否则抛业务异常
     */
    public static String transit(String current, String target) {
        if (!canTransit(current, target)) {
            throw new ServiceException("当前任务状态不允许该操作");
        }
        return target;
    }

    /** 停用收回额外允许待补正任务返回待分配。 */
    public static void requireDeactivationWithdrawal(String current) {
        if (!GsTaskStatus.RETURNED.equals(current)) {
            transit(current, GsTaskStatus.UNASSIGNED);
        }
    }

    /**
     * 转移是否允许
     */
    public static boolean canTransit(String current, String target) {
        Set<String> allowed = current == null ? null : TRANSITIONS.get(current);
        return allowed != null && allowed.contains(target);
    }

    /**
     * 是否已到终态（已放行或已取消）
     */
    public static boolean isTerminal(String status) {
        return GsTaskStatus.RELEASED.equals(status) || GsTaskStatus.CANCELLED.equals(status);
    }
}
