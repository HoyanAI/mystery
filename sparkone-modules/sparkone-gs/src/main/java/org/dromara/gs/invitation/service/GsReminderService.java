package org.dromara.gs.invitation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.invitation.domain.GsTaskReminder;
import org.dromara.gs.invitation.mapper.GsTaskReminderMapper;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 任务提醒：待执行、执行中的任务按轮次快照里的提醒设置发邮件，只提醒，不改变任务状态与归属。
 * 去重靠 gs_task_reminder 的 (task_id, kind, ready_time) 唯一索引：插入冲突视为已提醒；ready_time 为空的任务跳过。
 * 忽略租户只读查出 (租户, 任务)，再逐租户切换上下文处理。定时任务与开发环境手工触发共用本服务
 *
 * @author jin
 */
@Slf4j
@Service
public class GsReminderService {

    /** 单次最多扫描的任务数 */
    static final int BATCH_LIMIT = 5000;

    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final GsTaskReminderMapper reminderMapper;
    private final GsNotifyService notifyService;
    private final TransactionTemplate tx;

    public GsReminderService(GsTaskMapper taskMapper, GsRoundMapper roundMapper, GsVisitorMapper visitorMapper,
                             GsTaskReminderMapper reminderMapper, GsNotifyService notifyService,
                             PlatformTransactionManager transactionManager) {
        this.taskMapper = taskMapper;
        this.roundMapper = roundMapper;
        this.visitorMapper = visitorMapper;
        this.reminderMapper = reminderMapper;
        this.notifyService = notifyService;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 处理所有租户到期的提醒
     *
     * @return 发出的提醒数
     */
    public int remindDue() {
        Date now = new Date();
        // 预过滤：最短提醒时长是 1 小时，计时不足 1 小时的任务一定没有到期
        Date cutoff = new Date(now.getTime() - GsReminderPolicy.minimumWindowMillis());
        Supplier<List<GsTask>> query = () -> taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getTenantId, GsTask::getTaskId)
            .in(GsTask::getStatus, GsTaskStatus.READY, GsTaskStatus.DOING)
            .isNotNull(GsTask::getReadyTime)
            .isNotNull(GsTask::getVisitorId)
            .le(GsTask::getReadyTime, cutoff)
            // 排除已发完应发提醒的任务，免得已提醒的老任务占满批量上限：
            // 本计时周期已发过天数提醒，且（执行中只有天数提醒，或小时提醒也已发过）
            .notExists("select 1 from gs_task_reminder r where r.task_id = gs_task.task_id"
                + " and r.kind = 'days' and r.ready_time = gs_task.ready_time"
                + " and (gs_task.status = 'doing' or exists (select 1 from gs_task_reminder h"
                + " where h.task_id = gs_task.task_id and h.kind = 'hours' and h.ready_time = gs_task.ready_time))")
            .orderByAsc(GsTask::getReadyTime)
            .last("limit " + BATCH_LIMIT));
        List<GsTask> found = TenantHelper.ignore(query);
        Map<String, List<Long>> byTenant = new LinkedHashMap<>();
        for (GsTask t : found) {
            byTenant.computeIfAbsent(t.getTenantId(), k -> new ArrayList<>()).add(t.getTaskId());
        }
        int total = 0;
        for (Map.Entry<String, List<Long>> e : byTenant.entrySet()) {
            try {
                Integer n = TenantHelper.dynamic(e.getKey(), () -> remindInTenant(e.getValue(), now));
                total += n == null ? 0 : n;
            } catch (Exception ex) {
                log.error("租户 {} 任务提醒处理失败", e.getKey(), ex);
            }
        }
        return total;
    }

    private int remindInTenant(List<Long> taskIds, Date now) {
        List<GsTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .in(GsTask::getTaskId, taskIds)
            .in(GsTask::getStatus, GsTaskStatus.READY, GsTaskStatus.DOING)
            .isNotNull(GsTask::getReadyTime)
            .isNotNull(GsTask::getVisitorId));
        if (tasks.isEmpty()) {
            return 0;
        }
        Map<Long, GsRound> rounds = roundMapper.selectList(new LambdaQueryWrapper<GsRound>()
                .in(GsRound::getRoundId, tasks.stream().map(GsTask::getRoundId).collect(Collectors.toSet())))
            .stream().collect(Collectors.toMap(GsRound::getRoundId, Function.identity()));
        Map<Long, GsVisitor> visitors = visitorMapper.selectList(new LambdaQueryWrapper<GsVisitor>()
                .in(GsVisitor::getVisitorId, new HashSet<>(tasks.stream().map(GsTask::getVisitorId).toList())))
            .stream().collect(Collectors.toMap(GsVisitor::getVisitorId, Function.identity()));
        int sent = 0;
        for (GsTask task : tasks) {
            GsRound round = rounds.get(task.getRoundId());
            GsReminderPolicy policy = GsReminderPolicy.parse(round == null ? null : round.getConfigSnapshot());
            for (String kind : policy.dueKinds(task.getStatus(), task.getReadyTime(), now)) {
                GsVisitor visitor = visitors.get(task.getVisitorId());
                if (remindOnce(task, kind, task.getReadyTime(), now,
                    () -> notifyService.reminder(visitor, task, round, kind, policy.amount(kind)))) {
                    sent++;
                }
            }
        }
        return sent;
    }

    /**
     * 提醒已确认承接、但还没通过本轮考试的人。时长沿用同一套提醒设置，从确认承接的时间起算
     *
     * @return 发出的提醒数
     */
    public int remindExamDue() {
        Date now = new Date();
        Date cutoff = new Date(now.getTime() - GsReminderPolicy.minimumWindowMillis());
        Supplier<List<GsTask>> query = () -> taskMapper.selectList(waitingExam(cutoff)
            .select(GsTask::getTenantId, GsTask::getTaskId)
            .notExists("select 1 from gs_task_reminder r where r.task_id = gs_task.task_id"
                + " and r.kind = 'exam_days' and r.ready_time = gs_task.assigned_time"
                + " and exists (select 1 from gs_task_reminder h where h.task_id = gs_task.task_id"
                + " and h.kind = 'exam_hours' and h.ready_time = gs_task.assigned_time)")
            .orderByAsc(GsTask::getAssignedTime)
            .last("limit " + BATCH_LIMIT));
        Map<String, List<Long>> byTenant = new LinkedHashMap<>();
        for (GsTask t : TenantHelper.ignore(query)) {
            byTenant.computeIfAbsent(t.getTenantId(), k -> new ArrayList<>()).add(t.getTaskId());
        }
        int total = 0;
        for (Map.Entry<String, List<Long>> e : byTenant.entrySet()) {
            try {
                Integer n = TenantHelper.dynamic(e.getKey(), () -> remindExamInTenant(e.getValue(), cutoff, now));
                total += n == null ? 0 : n;
            } catch (Exception ex) {
                log.error("租户 {} 考试提醒处理失败", e.getKey(), ex);
            }
        }
        return total;
    }

    /** 待准入、本轮配置了考试、还没有准入通过的任务 */
    private static LambdaQueryWrapper<GsTask> waitingExam(Date cutoff) {
        return new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getStatus, GsTaskStatus.GATED)
            .isNotNull(GsTask::getVisitorId)
            .le(GsTask::getAssignedTime, cutoff)
            .exists("select 1 from gs_round r where r.round_id = gs_task.round_id"
                + " and r.admission_required and r.exam_version_id is not null and r.status in ('running', 'closing')")
            .notExists("select 1 from gs_admission a where a.round_id = gs_task.round_id"
                + " and a.visitor_id = gs_task.visitor_id and a.passed");
    }

    private int remindExamInTenant(List<Long> taskIds, Date cutoff, Date now) {
        int sent = 0;
        for (GsTask task : taskMapper.selectList(waitingExam(cutoff).in(GsTask::getTaskId, taskIds))) {
            GsRound round = roundMapper.selectById(task.getRoundId());
            GsVisitor visitor = visitorMapper.selectById(task.getVisitorId());
            if (round == null || visitor == null || !GsVisitorConstants.STATUS_NORMAL.equals(visitor.getStatus())) {
                continue;
            }
            GsReminderPolicy policy = GsReminderPolicy.parse(round.getConfigSnapshot());
            for (String kind : policy.dueKinds(GsTaskStatus.READY, task.getAssignedTime(), now)) {
                if (remindOnce(task, GsReminderPolicy.EXAM_PREFIX + kind, task.getAssignedTime(), now,
                    () -> notifyService.examReminder(visitor, task, round, kind, policy.amount(kind)))) {
                    sent++;
                }
            }
        }
        return sent;
    }

    /**
     * 插入去重记录并在提交后发邮件。同一周期已提醒过（唯一索引冲突）返回 false
     */
    private boolean remindOnce(GsTask task, String kind, Date startTime, Date now, Runnable notify) {
        try {
            tx.executeWithoutResult(s -> {
                GsTaskReminder r = new GsTaskReminder();
                r.setTaskId(task.getTaskId());
                r.setKind(kind);
                r.setReadyTime(startTime);
                r.setSentTime(now);
                reminderMapper.insert(r);
                notify.run();
            });
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        } catch (Exception e) {
            log.warn("任务 {} 的提醒处理失败：{}", task.getTaskId(), e.getMessage());
            return false;
        }
    }
}
