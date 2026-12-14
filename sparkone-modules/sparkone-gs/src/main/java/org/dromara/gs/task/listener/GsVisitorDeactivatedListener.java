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
 * 访问员停用或拉黑后：先撤销其在所有租户还没确定承接的有效邀请（已发出、已接受），
 * 再撤回其在所有租户未完成（待准入、待执行、执行中）的任务。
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
        revokeInvitations(visitorId, reason);
        // 只读：忽略租户查出 (tenant_id, task_id)，不在这个范围里做任何写入
        Supplier<List<GsTask>> query = () -> taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getTenantId, GsTask::getTaskId)
            .eq(GsTask::getVisitorId, visitorId)
            .in(GsTask::getStatus, WITHDRAWABLE));
        List<GsTask> found = TenantHelper.ignore(query);
        Map<String, List<Long>> byTenant = new LinkedHashMap<>();
        for (GsTask t : found) {
            byTenant.computeIfAbsent(t.getTenantId(), k -> new ArrayList<>()).add(t.getTaskId());
        }
        for (Map.Entry<String, List<Long>> e : byTenant.entrySet()) {
            try {
                TenantHelper.dynamic(e.getKey(), () -> withdrawInTenant(visitorId, e.getValue(), reason));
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

    private void withdrawInTenant(Long visitorId, List<Long> taskIds, String reason) {
        for (Long taskId : taskIds) {
            // 在租户上下文里重新读取，状态以此刻为准，不符合的直接跳过（不靠异常）
            GsTask task = taskMapper.selectById(taskId);
            if (task == null || !visitorId.equals(task.getVisitorId()) || !WITHDRAWABLE.contains(task.getStatus())) {
                continue;
            }
            try {
                // 每个任务一个独立事务：单条失败只回滚自己，不影响同租户其他任务
                tx.executeWithoutResult(status -> transitionService.withdraw(task, reason));
            } catch (Exception ex) {
                log.warn("撤回任务 {} 失败：{}", taskId, ex.getMessage());
            }
        }
    }
}
