package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.GsAuditFlow;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.domain.GsSettlementItem;
import org.dromara.gs.review.domain.bo.GsStepBo;
import org.dromara.gs.review.domain.vo.GsBatchReleaseVo;
import org.dromara.gs.review.domain.vo.GsReviewResultVo;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    private final GsReportVersionMapper reportMapper;
    private final GsSettlementItemMapper settlementMapper;
    private final GsVisitorMapper visitorMapper;
    private final TransactionTemplate tx;

    public GsReleaseService(GsReviewData data, GsTaskMapper taskMapper, GsTaskTransitionService transitionService,
                            GsReportVersionMapper reportMapper, GsSettlementItemMapper settlementMapper,
                            GsVisitorMapper visitorMapper, PlatformTransactionManager transactionManager) {
        this.data = data;
        this.taskMapper = taskMapper;
        this.transitionService = transitionService;
        this.reportMapper = reportMapper;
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
        GsRound round = data.roundOf(task);
        List<GsAuditStep> steps = GsAuditFlow.parseSteps(round == null ? null : round.getConfigSnapshot());
        if (!GsAuditFlow.isQcStep(steps, task.getCurrentStep())) {
            throw new ServiceException("当前步骤不是 QC 步骤，不能放行");
        }
        GsAnswerSheet sheet = data.sheetOf(task);
        if (sheet == null) {
            throw new ServiceException("任务尚未提交作答");
        }
        GsReviewData.VersionInfo version = data.version(task.getVersionId());
        List<GsAnswerItem> items = data.itemsBySheet(List.of(sheet.getSheetId())).getOrDefault(sheet.getSheetId(), List.of());
        FinalAnswerComposer.Result c = FinalAnswerComposer.compose(version.schema(), GsReviewData.layers(items), version.scoreMode());
        if (!c.complete()) {
            throw new ServiceException(GsReviewService.missingMessage(version.schema(), c.missing()));
        }
        Date now = new Date();
        // 先做带状态条件的转移：并发的第二次放行在这里失败，不会走到下面的插入
        transitionService.moveReview(task, GsTaskStatus.RELEASED, null, null, now, batch ? "release_batch" : "release", null);

        GsReportVersion report = new GsReportVersion();
        report.setTenantId(task.getTenantId());
        report.setTaskId(task.getTaskId());
        report.setVersionNo(nextVersionNo(task.getTaskId()));
        report.setSource(SOURCE_RELEASE);
        report.setVersionId(version.versionId());
        report.setAnswers(QuestionnaireJson.write(answersSnapshot(c)));
        report.setQuestionScores(QuestionnaireJson.write(c.score().questionScores()));
        report.setModuleScores(QuestionnaireJson.write(c.moduleScores()));
        report.setSkipped(QuestionnaireJson.write(c.skipped()));
        report.setTotal(c.total() == null ? null : BigDecimal.valueOf(c.total()));
        report.setScoreMode(version.scoreMode());
        report.setCreatedBy(currentUserId());
        reportMapper.insert(report);

        GsSettlementItem item = new GsSettlementItem();
        item.setTenantId(task.getTenantId());
        item.setTaskId(task.getTaskId());
        item.setVisitorId(task.getVisitorId());
        item.setRoundId(task.getRoundId());
        item.setAmount(task.getFinalPrice() == null ? BigDecimal.ZERO : task.getFinalPrice());
        item.setStatus("pending");
        settlementMapper.insert(item);

        // gs_visitor 是平台级表：完成数加一，最近执行日期取较晚的（答卷首次提交日期）
        LocalDate executed = (sheet.getFirstSubmitTime() == null ? now : sheet.getFirstSubmitTime())
            .toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        visitorMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getVisitorId, task.getVisitorId())
            .setSql("completed_count = completed_count + 1, last_executed_date = GREATEST(COALESCE(last_executed_date, DATE '"
                + executed + "'), DATE '" + executed + "')"));
    }

    private int nextVersionNo(Long taskId) {
        List<GsReportVersion> last = reportMapper.selectList(new LambdaQueryWrapper<GsReportVersion>()
            .select(GsReportVersion::getVersionNo).eq(GsReportVersion::getTaskId, taskId)
            .orderByDesc(GsReportVersion::getVersionNo).last("limit 1"));
        return last.isEmpty() ? 1 : last.get(0).getVersionNo() + 1;
    }

    /** 每题最终值与来源层 */
    static Map<String, Object> answersSnapshot(FinalAnswerComposer.Result c) {
        Map<String, Object> r = new LinkedHashMap<>();
        c.questions().forEach((k, f) -> {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("value", f.answer());
            one.put("judged", f.judged());
            one.put("layer", f.layer());
            one.put("skipped", f.skipped());
            r.put(k, one);
        });
        return r;
    }

    private static Long currentUserId() {
        try {
            return LoginHelper.getUserId();
        } catch (Exception e) {
            return null;
        }
    }
}
