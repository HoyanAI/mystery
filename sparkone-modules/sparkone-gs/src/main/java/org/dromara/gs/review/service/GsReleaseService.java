package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.GsAuditFlow;
import org.dromara.gs.review.domain.GsSettlementItem;
import org.dromara.gs.review.domain.bo.GsStepBo;
import org.dromara.gs.review.domain.vo.GsBatchReleaseVo;
import org.dromara.gs.review.domain.vo.GsReviewResultVo;
import org.dromara.gs.review.mapper.GsSettlementItemMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

/**
 * 放行。放行在一个事务里完成：锁任务行、确认状态与步骤、再次确认所有题有最终值、按最终值计分、
 * 插入报告版本、插入结算条目、任务转 released、访问员完成数加一。
 * 重复放行不会重复生成：状态条件更新让第二次请求失败，报告版本与结算条目另有唯一约束兜底
 *
 * @author jin
 */
@Slf4j
@Service
public class GsReleaseService {

    public static final String SOURCE_RELEASE = "release";
    private static final int BATCH_LIMIT = 2000;

    private final GsReviewData data;
    private final GsTaskMapper taskMapper;
    private final GsTaskTransitionService transitionService;
    private final GsReportVersionWriter versionWriter;
    private final GsSettlementItemMapper settlementMapper;
    private final GsVisitorMapper visitorMapper;
    private final TransactionTemplate tx;

    public GsReleaseService(GsReviewData data, GsTaskMapper taskMapper, GsTaskTransitionService transitionService,
                            GsReportVersionWriter versionWriter, GsSettlementItemMapper settlementMapper,
                            GsVisitorMapper visitorMapper, PlatformTransactionManager transactionManager) {
        this.data = data;
        this.taskMapper = taskMapper;
        this.transitionService = transitionService;
        this.versionWriter = versionWriter;
        this.settlementMapper = settlementMapper;
        this.visitorMapper = visitorMapper;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** 单个放行 */
    @Transactional(rollbackFor = Exception.class)
    public GsReviewResultVo release(Long taskId, GsStepBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = data.lockTask(taskId);
        if (!GsTaskStatus.QC.equals(task.getStatus()) || task.getCurrentStep() == null) {
            throw new ServiceException(GsTaskStatus.RELEASED.equals(task.getStatus()) ? "任务已放行" : "任务当前不在待放行状态");
        }
        if (!bo.getStep().equals(task.getCurrentStep())) {
            throw new ServiceException(GsTaskTransitionService.STALE);
        }
        releaseLocked(task, false);
        return new GsReviewResultVo(task.getStatus(), task.getCurrentStep());
    }

    /**
     * 批量放行：只放行该轮里在 QC 步骤且未被抽中的任务；抽中的必须逐个放行。
     * 每个任务单独一个事务，某个任务不满足条件（缺判定等）不影响其他任务
     */
    public GsBatchReleaseVo releaseBatch(Long roundId) {
        GsTenantGuard.requireBrandTenant();
        List<Long> ids = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
                .select(GsTask::getTaskId)
                .eq(GsTask::getRoundId, roundId).eq(GsTask::getStatus, GsTaskStatus.QC)
                .eq(GsTask::getQcSampled, false).orderByAsc(GsTask::getTaskId).last("limit " + BATCH_LIMIT))
            .stream().map(GsTask::getTaskId).toList();
        long sampled = taskMapper.selectCount(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getRoundId, roundId).eq(GsTask::getStatus, GsTaskStatus.QC).eq(GsTask::getQcSampled, true));
        int released = 0;
        int failed = 0;
        for (Long id : ids) {
            try {
                if (Boolean.TRUE.equals(tx.execute(status -> releaseOneUnsampled(id)))) {
                    released++;
                }
            } catch (Exception e) {
                failed++;
                log.warn("批量放行：任务 {} 未放行：{}", id, e.getMessage());
            }
        }
        GsBatchReleaseVo vo = new GsBatchReleaseVo(released, (int) sampled, 0, 0);
        vo.setFailed(failed);
        vo.setRemaining(taskMapper.selectCount(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getRoundId, roundId).eq(GsTask::getStatus, GsTaskStatus.QC)
            .eq(GsTask::getQcSampled, false)).intValue());
        return vo;
    }

    /** 批量放行中的单个任务（调用方开独立事务）。返回是否放行（状态已变、被抽中返回 false） */
    boolean releaseOneUnsampled(Long taskId) {
        GsTask task = data.lockTask(taskId);
        if (!GsTaskStatus.QC.equals(task.getStatus()) || Boolean.TRUE.equals(task.getQcSampled())) {
            return false;
        }
        releaseLocked(task, true);
        return true;
    }

    /**
     * 放行核心。调用方须已锁任务行、确认任务在 QC 步骤，并在任务所属租户上下文与事务里
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseLocked(GsTask task, boolean batch) {
        if (!GsTaskStatus.QC.equals(task.getStatus())) {
            throw new ServiceException(GsTaskStatus.RELEASED.equals(task.getStatus()) ? "任务已放行" : "任务当前不在待放行状态");
        }
        if (task.getFinalPrice() == null) {
            throw new ServiceException("任务没有最终单价，不能放行");
        }
        GsRound round = data.roundOf(task);
        List<GsAuditStep> steps = GsAuditFlow.parseSteps(round == null ? null : round.getConfigSnapshot());
        if (!GsAuditFlow.isQcStep(steps, task.getCurrentStep())) {
            throw new ServiceException("当前步骤不是 QC 步骤，不能放行");
        }
        GsReportVersionWriter.Source source = versionWriter.load(task);
        GsAnswerSheet sheet = source.sheet();
        GsReviewData.VersionInfo version = source.version();
        FinalAnswerComposer.Result c = versionWriter.compose(source);
        if (!c.complete()) {
            throw new ServiceException(GsReviewService.missingMessage(version.schema(), c.missing()));
        }
        Date now = new Date();
        // 先做带状态条件的转移：并发的第二次放行在这里失败，不会走到下面的插入
        transitionService.moveReview(task, GsTaskStatus.RELEASED, null, null, now, batch ? "release_batch" : "release", null);

        versionWriter.insert(task, version, c, SOURCE_RELEASE, null);

        GsSettlementItem item = new GsSettlementItem();
        item.setTenantId(task.getTenantId());
        item.setTaskId(task.getTaskId());
        item.setVisitorId(task.getVisitorId());
        item.setRoundId(task.getRoundId());
        item.setAmount(task.getFinalPrice());
        item.setStatus("pending");
        item.setKind("task");
        settlementMapper.insert(item);

        // gs_visitor 是平台级表：完成数加一，最近执行日期取较晚的（答卷首次提交日期）
        LocalDate executed = (sheet.getFirstSubmitTime() == null ? now : sheet.getFirstSubmitTime())
            .toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        visitorMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getVisitorId, task.getVisitorId())
            .setSql("completed_count = completed_count + 1, last_executed_date = GREATEST(COALESCE(last_executed_date, DATE '"
                + executed + "'), DATE '" + executed + "')"));
    }
}
