package org.dromara.gs.task.listener;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.invitation.service.GsInvitationService;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.visitor.event.GsVisitorDeactivatedEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 访问员停用或拉黑后，先撤销各品牌未确定承接的邀请，再收回未完成的任务。
 * 停用还收回待补正任务，保留答卷和已保存附件。
 * 先在忽略租户的范围里只读查出 (租户, 任务)，再按租户切换上下文逐个撤回并写审计；
 * 一个租户或一个任务失败只记日志，不影响其他租户与任务。
 * 停用事务提交后才执行；没有事务时（例如直接发布事件）也立即执行。
 *
 * @author jin
 */
@Slf4j
@Component
public class GsVisitorDeactivatedListener {

    static final List<String> WITHDRAWABLE = List.of(GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING);
    private static final List<String> WITHDRAWABLE_AFTER_DISABLE =
        List.of(GsTaskStatus.GATED, GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.RETURNED);

    private final GsTaskMapper taskMapper;
    private final GsTaskTransitionService transitionService;
    private final GsInvitationMapper invitationMapper;
    private final GsInvitationService invitationService;
    private final TransactionTemplate tx;

    public GsVisitorDeactivatedListener(GsTaskMapper taskMapper, GsTaskTransitionService transitionService,
                                        GsInvitationMapper invitationMapper, GsInvitationService invitationService,
                                        PlatformTransactionManager transactionManager) {
        this.taskMapper = taskMapper;
        this.transitionService = transitionService;
        this.invitationMapper = invitationMapper;
        this.invitationService = invitationService;
        this.tx = new TransactionTemplate(transactionManager);
        // 提交后的回调里原事务已结束，每个租户另开事务
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 处理访问员停用事件
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDeactivated(GsVisitorDeactivatedEvent event) {
        withdrawAll(event.visitorId(), "访问员" + (event.reason() == null ? "停用" : event.reason()));
    }

    /**
     * 撤回该访问员在所有租户的未完成任务
     */
    public void withdrawAll(Long visitorId, String reason) {
        withdrawAll(visitorId, reason, false);
    }

    /** 停用前的提示数量，按各品牌仍归该访问员的待补正任务统计。 */
    public long countReturnedTasks(Long visitorId) {
        return countTasks(visitorId, List.of(GsTaskStatus.RETURNED));
    }

    /** 停用提交后执行及复核，允许再次请求处理仍归该访问员的未完成事项。 */
    public PendingCleanup withdrawAfterDisable(Long visitorId) {
        withdrawAll(visitorId, "访问员停用", true);
        long invitations = TenantHelper.ignore(() -> invitationMapper.selectCount(new LambdaQueryWrapper<GsInvitation>()
            .eq(GsInvitation::getVisitorId, visitorId)
            .in(GsInvitation::getStatus, GsInvitationStatus.OPEN)));
        return new PendingCleanup(countTasks(visitorId, WITHDRAWABLE_AFTER_DISABLE), invitations);
    }

    public record PendingCleanup(long tasks, long invitations) {
    }

    private long countTasks(Long visitorId, List<String> statuses) {
        return TenantHelper.ignore(() -> taskMapper.selectCount(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getVisitorId, visitorId)
            .in(GsTask::getStatus, statuses)));
    }

    private void withdrawAll(Long visitorId, String reason, boolean disabled) {
        revokeInvitations(visitorId, reason);
        List<String> statuses = disabled ? WITHDRAWABLE_AFTER_DISABLE : WITHDRAWABLE;
        // 只读：忽略租户查出 (tenant_id, task_id)，不在这个范围里做任何写入
        Supplier<List<GsTask>> query = () -> taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getTenantId, GsTask::getTaskId)
            .eq(GsTask::getVisitorId, visitorId)
            .in(GsTask::getStatus, statuses));
        List<GsTask> found = TenantHelper.ignore(query);
        Map<String, List<Long>> byTenant = new LinkedHashMap<>();
        for (GsTask t : found) {
            byTenant.computeIfAbsent(t.getTenantId(), k -> new ArrayList<>()).add(t.getTaskId());
        }
        for (Map.Entry<String, List<Long>> e : byTenant.entrySet()) {
            try {
                TenantHelper.dynamic(e.getKey(), () -> withdrawInTenant(visitorId, e.getValue(), reason, statuses, disabled));
            } catch (Exception ex) {
                log.error("访问员 {} 停用后撤回租户 {} 的任务失败", visitorId, e.getKey(), ex);
            }
        }
    }

    /**
     * 撤销该访问员在所有租户的有效邀请（已发出、已接受）。已选中的邀请随任务撤回一起解除
     */
    private void revokeInvitations(Long visitorId, String reason) {
        Supplier<List<GsInvitation>> query = () -> invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .select(GsInvitation::getTenantId, GsInvitation::getInvitationId)
            .eq(GsInvitation::getVisitorId, visitorId)
            .in(GsInvitation::getStatus, GsInvitationStatus.OPEN));
        List<GsInvitation> found = TenantHelper.ignore(query);
        Map<String, List<Long>> byTenant = new LinkedHashMap<>();
        for (GsInvitation inv : found) {
            byTenant.computeIfAbsent(inv.getTenantId(), k -> new ArrayList<>()).add(inv.getInvitationId());
        }
        for (Map.Entry<String, List<Long>> e : byTenant.entrySet()) {
            try {
                TenantHelper.dynamic(e.getKey(), () -> tx.executeWithoutResult(
                    status -> invitationService.revokeOpenByIds(e.getValue(), reason)));
            } catch (Exception ex) {
                log.error("访问员 {} 停用后撤销租户 {} 的邀请失败", visitorId, e.getKey(), ex);
            }
        }
    }

    private void withdrawInTenant(Long visitorId, List<Long> taskIds, String reason,
                                  List<String> statuses, boolean disabled) {
        for (Long taskId : taskIds) {
            try {
                tx.executeWithoutResult(status -> {
                    GsTask task = taskMapper.selectById(taskId);
                    if (task == null || !visitorId.equals(task.getVisitorId()) || !statuses.contains(task.getStatus())) {
                        return;
                    }
                    if (disabled) {
                        transitionService.withdrawAfterDeactivation(task, reason);
                    } else {
                        transitionService.withdraw(task, reason);
                    }
                });
            } catch (Exception ex) {
                log.warn("收回访问员 {} 的任务 {} 失败", visitorId, taskId, ex);
            }
        }
    }
}
