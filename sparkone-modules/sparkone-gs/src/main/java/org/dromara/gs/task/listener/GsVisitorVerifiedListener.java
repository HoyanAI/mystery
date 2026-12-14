package org.dromara.gs.task.listener;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskOpenService;
import org.dromara.gs.visitor.event.GsVisitorVerifiedEvent;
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
 * 访问员认证审核通过后，按租户把其满足开放规则的待准入任务推进为待执行。
 * 写法与停用监听一致：忽略租户只读查出 (租户, 任务)，再逐租户切换上下文、每个任务一个独立事务（REQUIRES_NEW）。
 * 一个任务或租户失败只记日志，不影响其他
 *
 * @author jin
 */
@Slf4j
@Component
public class GsVisitorVerifiedListener {

    private final GsTaskMapper taskMapper;
    private final GsTaskOpenService openService;
    private final TransactionTemplate tx;

    public GsVisitorVerifiedListener(GsTaskMapper taskMapper, GsTaskOpenService openService,
                                     PlatformTransactionManager transactionManager) {
        this.taskMapper = taskMapper;
        this.openService = openService;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 处理认证通过事件；审核事务提交后才执行
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onVerified(GsVisitorVerifiedEvent event) {
        openAll(event.visitorId());
    }

    /**
     * 推进该访问员在所有租户的待准入任务
     */
    public void openAll(Long visitorId) {
        Supplier<List<GsTask>> query = () -> taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getTenantId, GsTask::getTaskId)
            .eq(GsTask::getVisitorId, visitorId)
            .eq(GsTask::getStatus, GsTaskStatus.GATED));
        List<GsTask> found = TenantHelper.ignore(query);
        Map<String, List<Long>> byTenant = new LinkedHashMap<>();
        for (GsTask t : found) {
            byTenant.computeIfAbsent(t.getTenantId(), k -> new ArrayList<>()).add(t.getTaskId());
        }
        for (Map.Entry<String, List<Long>> e : byTenant.entrySet()) {
            try {
                TenantHelper.dynamic(e.getKey(), () -> openInTenant(visitorId, e.getValue()));
            } catch (Exception ex) {
                log.error("访问员 {} 认证通过后推进租户 {} 的任务失败", visitorId, e.getKey(), ex);
            }
        }
    }

    private void openInTenant(Long visitorId, List<Long> taskIds) {
        for (Long taskId : taskIds) {
            // 在租户上下文里重新读取，状态与承接人以此刻为准
            GsTask task = taskMapper.selectById(taskId);
            if (task == null || !visitorId.equals(task.getVisitorId()) || !GsTaskStatus.GATED.equals(task.getStatus())) {
                continue;
            }
            try {
                tx.executeWithoutResult(status -> openService.tryOpen(task));
            } catch (Exception ex) {
                log.warn("推进任务 {} 失败：{}", taskId, ex.getMessage());
            }
        }
    }
}
