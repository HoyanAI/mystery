package org.dromara.gs.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsPriceAdjust;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsPriceAdjustMapper;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单店任务状态变更的唯一入口：状态机检查，带当前状态的条件更新，写审计日志。
 * 不检查租户守卫，调用方负责先进入正确的租户上下文（后台接口已有守卫，事件监听按租户切换）。
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsTaskTransitionService {

    public static final String STALE = "状态已变化，请刷新";

    private final GsTaskMapper taskMapper;
    private final GsPriceAdjustMapper priceAdjustMapper;
    private final GsAuditLogService auditLogService;

    /**
     * 撤回：gated、ready、doing 回到待分配，承接人清空（原访问员的草稿留存）
     */
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(GsTask task, String reason) {
        GsTaskStateMachine.transit(task.getStatus(), GsTaskStatus.UNASSIGNED);
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, task.getStatus())
            .set(GsTask::getStatus, GsTaskStatus.UNASSIGNED)
            .set(GsTask::getVisitorId, null)
            .set(GsTask::getCurrentStep, null)
            .set(GsTask::getReadyTime, null));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", task.getStatus());
        before.put("visitorId", task.getVisitorId());
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), "withdraw", before,
            Map.of("status", GsTaskStatus.UNASSIGNED), reason);
    }

    /**
     * 取消：放行前任一状态进入已取消；未处理的待审批调价一并驳回
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancel(GsTask task, String reason) {
        GsTaskStateMachine.transit(task.getStatus(), GsTaskStatus.CANCELLED);
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, task.getTaskId())
            .eq(GsTask::getStatus, task.getStatus())
            .set(GsTask::getStatus, GsTaskStatus.CANCELLED)
            .set(GsTask::getCancelReason, reason));
        if (rows == 0) {
            throw new ServiceException(STALE);
        }
        // 任务行已被上面的条件更新锁住，再处理调价记录（加锁顺序：任务 再 调价记录）
        Long operator = currentUserId();
        List<GsPriceAdjust> pending = priceAdjustMapper.selectList(new LambdaQueryWrapper<GsPriceAdjust>()
            .eq(GsPriceAdjust::getTaskId, task.getTaskId()).eq(GsPriceAdjust::getStatus, "pending"));
        for (GsPriceAdjust adj : pending) {
            int n = priceAdjustMapper.update(null, new LambdaUpdateWrapper<GsPriceAdjust>()
                .eq(GsPriceAdjust::getAdjustId, adj.getAdjustId())
                .eq(GsPriceAdjust::getStatus, "pending")
                .set(GsPriceAdjust::getStatus, "rejected")
                .set(GsPriceAdjust::getApprover, operator)
                .set(GsPriceAdjust::getApproveTime, new Date())
                .set(GsPriceAdjust::getApproveRemark, "任务取消，自动驳回"));
            if (n > 0) {
                auditLogService.record(GsAuditLogService.BIZ_PRICE, adj.getAdjustId(), "reject",
                    Map.of("status", "pending"), Map.of("status", "rejected"), "任务取消，自动驳回");
            }
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", task.getStatus());
        before.put("visitorId", task.getVisitorId());
        auditLogService.record(GsAuditLogService.BIZ_TASK, task.getTaskId(), "cancel", before,
            Map.of("status", GsTaskStatus.CANCELLED), reason);
    }

    private static Long currentUserId() {
        try {
            return LoginHelper.getUserId();
        } catch (Exception e) {
            return null;
        }
    }
}
