package org.dromara.gs.review.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.service.UserService;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.answer.service.AnswerProgress;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.dictation.domain.GsDictation;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.questionnaire.engine.AnswerValueValidator;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.GsAuditFlow;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.domain.bo.GsJudgementBo;
import org.dromara.gs.review.domain.bo.GsReturnBo;
import org.dromara.gs.review.domain.bo.GsReviewQueryBo;
import org.dromara.gs.review.domain.vo.GsReportVersionVo;
import org.dromara.gs.review.domain.vo.GsReviewDetailVo;
import org.dromara.gs.review.domain.vo.GsReviewResultVo;
import org.dromara.gs.review.domain.vo.GsReviewTaskVo;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.gs.task.service.impl.GsTaskServiceImpl;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 审核工作台服务：列表、详情、保存判定、通过、退回、报告版本。放行见 {@link GsReleaseService}。
 * 每个方法开头要求品牌租户；每个写操作先锁任务行，并校验传入的 step 等于当前步骤（防重复点击与过期页面）。
 *
 * @author jin
 */
@Service
@RequiredArgsConstructor
public class GsReviewService {

    private static final Set<String> REVIEW_STATUSES = Set.of(GsTaskStatus.SCORING, GsTaskStatus.QC);
    private static final Duration PREVIEW_TTL = Duration.ofHours(1);
    private static final int MAX_LISTED_MISSING = 20;

    private final GsReviewData data;
    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final GsAnswerItemMapper itemMapper;
    private final GsAnswerSheetMapper sheetMapper;
    private final GsAttachmentMapper attachmentMapper;
    private final GsDictationMapper dictationMapper;
    private final GsObjectStore store;
    private final GsTaskTransitionService transitionService;
    private final GsAuditLogService auditLogService;
    private final GsNotifyService notifyService;
    private final GsReleaseService releaseService;
    private final GsReportVersionMapper reportMapper;
    private final UserService userService;
    private final GsReviewReturns returns;

    /** 一个任务的审核上下文 */
    private record Ctx(GsTask task, GsRound round, List<GsAuditStep> steps, GsReviewData.VersionInfo version,
                       GsAnswerSheet sheet, List<GsAnswerItem> items, FinalAnswerComposer.Result composed) {
    }

    // ---------------------------------------------------------------- 列表

    public long pendingReturnCount() {
        GsStaffGuard.requireInternalStaff();
        GsTenantGuard.requireBrandTenant();
        return taskMapper.selectCount(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getStatus, GsTaskStatus.SCORING).exists(GsReviewReturns.PENDING, LoginHelper.getUserId()));
    }

    public TableDataInfo<GsReviewTaskVo> list(GsReviewQueryBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        if (StrUtil.isNotBlank(bo.getStatus()) && !REVIEW_STATUSES.contains(bo.getStatus())) {
            throw new ServiceException("状态只能是 scoring 或 qc");
        }
        LambdaQueryWrapper<GsTask> lqw = new LambdaQueryWrapper<GsTask>()
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsTask::getStatus, bo.getStatus())
            .in(StrUtil.isBlank(bo.getStatus()), GsTask::getStatus, GsTaskStatus.SCORING, GsTaskStatus.QC)
            .eq(bo.getRoundId() != null, GsTask::getRoundId, bo.getRoundId())
            .eq(StrUtil.isNotBlank(bo.getStep()), GsTask::getCurrentStep, bo.getStep())
            .eq(bo.getQcSampled() != null, GsTask::getQcSampled, bo.getQcSampled())
            .like(StrUtil.isNotBlank(bo.getStoreCode()), GsTask::getStoreCode, bo.getStoreCode())
            .orderByAsc(GsTask::getTaskId);
        if (Boolean.TRUE.equals(bo.getPendingReturn())) {
            GsStaffGuard.requireInternalStaff();
            lqw.eq(GsTask::getStatus, GsTaskStatus.SCORING).exists(GsReviewReturns.PENDING, LoginHelper.getUserId());
        }
        if (Boolean.TRUE.equals(bo.getAiFailed())) {
            lqw.exists("select 1 from gs_answer_item i join gs_answer_sheet s on s.sheet_id = i.sheet_id"
                + " where i.task_id = gs_task.task_id and s.visitor_id = gs_task.visitor_id"
                + " and i.layer = 'ai' and i.judge_status = 'failed'");
        }
        Page<GsTask> page = taskMapper.selectPage(pageQuery.build(), lqw);
        TableDataInfo<GsReviewTaskVo> info = TableDataInfo.build(toRows(page.getRecords()));
        info.setTotal(page.getTotal());
        return info;
    }

    private List<GsReviewTaskVo> toRows(List<GsTask> tasks) {
        List<GsReviewTaskVo> rows = new ArrayList<>(tasks.size());
        if (tasks.isEmpty()) {
            return rows;
        }
        Map<Long, GsRound> rounds = roundMapper.selectByIds(tasks.stream().map(GsTask::getRoundId).collect(Collectors.toSet()))
            .stream().collect(Collectors.toMap(GsRound::getRoundId, Function.identity()));
        Set<Long> visitorIds = tasks.stream().map(GsTask::getVisitorId).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, GsVisitor> visitors = visitorIds.isEmpty() ? Map.of() : visitorMapper.selectByIds(visitorIds)
            .stream().collect(Collectors.toMap(GsVisitor::getVisitorId, Function.identity()));
        Map<String, GsAnswerSheet> sheets = new HashMap<>();
        for (GsAnswerSheet s : sheetMapper.selectList(new LambdaQueryWrapper<GsAnswerSheet>()
            .in(GsAnswerSheet::getTaskId, tasks.stream().map(GsTask::getTaskId).toList()))) {
            sheets.put(s.getTaskId() + ":" + s.getVisitorId(), s);
        }
        Map<Long, List<GsAnswerItem>> items = data.itemsBySheet(sheets.values().stream().map(GsAnswerSheet::getSheetId).toList());
        Map<Long, GsReviewData.VersionInfo> versions = new HashMap<>();
        Map<Long, List<GsAuditStep>> stepsByRound = new HashMap<>();
        Map<Long, List<GsAuditLog>> flows = GsStaffGuard.isInternalStaff()
            ? returns.flow(tasks.stream().map(GsTask::getTaskId).toList()) : Map.of();
        for (GsTask t : tasks) {
            GsRound round = rounds.get(t.getRoundId());
            List<GsAuditStep> steps = stepsByRound.computeIfAbsent(t.getRoundId(),
                k -> GsAuditFlow.parseSteps(round == null ? null : round.getConfigSnapshot()));
            GsAnswerSheet sheet = sheets.get(t.getTaskId() + ":" + t.getVisitorId());
            List<GsAnswerItem> its = sheet == null ? List.of() : items.getOrDefault(sheet.getSheetId(), List.of());
            GsReviewTaskVo vo = baseRow(t, round, steps, visitors.get(t.getVisitorId()), sheet);
            var events = flows.getOrDefault(t.getTaskId(), List.of());
            var flow = GsReviewReturns.sheetFlow(t.getVisitorId(), events);
            vo.setCkReadOnly(reviewReadOnly(t, flow));
            if (!vo.isCkReadOnly()) {
                vo.setPendingReturn(GsReviewReturns.pending(vo, steps, events, LoginHelper.getUserId()));
            }
            GsReviewData.VersionInfo version = versions.computeIfAbsent(t.getVersionId(), data::version);
            FinalAnswerComposer.Result c = FinalAnswerComposer.compose(version.schema(), GsReviewData.layers(its), version.scoreMode());
            vo.setPendingCount(c.missing().size());
            vo.setTotal(c.total());
            vo.setAiFailedCount((int) its.stream().filter(i -> GsAnswerLayer.AI.equals(i.getLayer())
                && FinalAnswerComposer.JUDGE_FAILED.equals(i.getJudgeStatus())).count());
            rows.add(vo);
        }
        return rows;
    }

    private static GsReviewTaskVo baseRow(GsTask t, GsRound round, List<GsAuditStep> steps, GsVisitor visitor, GsAnswerSheet sheet) {
        GsReviewTaskVo vo = new GsReviewTaskVo();
        vo.setTaskId(t.getTaskId());
        vo.setRoundId(t.getRoundId());
        vo.setRoundName(round == null ? null : round.getRoundName());
        vo.setStoreCode(t.getStoreCode());
        vo.setStoreName(t.getStoreName());
        vo.setCity(t.getCity());
        vo.setVisitorId(t.getVisitorId());
        vo.setVisitorName(visitor == null ? null : GsTaskServiceImpl.displayName(visitor));
        vo.setStatus(t.getStatus());
        vo.setCurrentStep(t.getCurrentStep());
        GsAuditStep step = t.getCurrentStep() == null ? null : GsAuditFlow.find(steps, t.getCurrentStep());
        vo.setCurrentStepName(step == null ? null : step.getName());
        vo.setSubmitCount(sheet == null || sheet.getSubmitCount() == null ? 0 : sheet.getSubmitCount());
        vo.setQcSampled(Boolean.TRUE.equals(t.getQcSampled()));
        vo.setLastSubmitTime(sheet == null ? null : sheet.getLastSubmitTime());
        vo.setFinalPrice(t.getFinalPrice());
        vo.setReturnReason(sheet == null ? null : sheet.getReturnReason());
        return vo;
    }

    // ---------------------------------------------------------------- 详情

    public GsReviewDetailVo detail(Long taskId) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = data.requireTask(taskId);
        return buildDetail(context(task));
    }

    /** 单店任务查看承接人仍在填写或补正的作答。尚无草稿时返回空。 */
    public GsReviewDetailVo draftDetail(Long taskId) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = data.requireTask(taskId);
        String status = task.getStatus();
        if (!GsTaskStatus.READY.equals(status) && !GsTaskStatus.DOING.equals(status) && !GsTaskStatus.RETURNED.equals(status)) {
            return null;
        }
        GsAnswerSheet sheet = data.sheetOf(task);
        if (sheet == null || (!GsSheetStatus.DRAFT.equals(sheet.getStatus()) && !GsSheetStatus.RETURNED.equals(sheet.getStatus()))) {
            return null;
        }
        return buildDetail(context(task, sheet));
    }

    private Ctx context(GsTask task) {
        GsAnswerSheet sheet = data.sheetOf(task);
        if (sheet == null) {
            throw new ServiceException("任务尚未提交作答");
        }
        return context(task, sheet);
    }

    private Ctx context(GsTask task, GsAnswerSheet sheet) {
        GsRound round = data.roundOf(task);
        List<GsAuditStep> steps = GsAuditFlow.parseSteps(round == null ? null : round.getConfigSnapshot());
        GsReviewData.VersionInfo version = data.version(task.getVersionId());
        List<GsAnswerItem> items = data.itemsBySheet(List.of(sheet.getSheetId())).getOrDefault(sheet.getSheetId(), List.of());
        FinalAnswerComposer.Result composed = FinalAnswerComposer.compose(version.schema(), GsReviewData.layers(items), version.scoreMode());
        return new Ctx(task, round, steps, version, sheet, items, composed);
    }

    private GsReviewDetailVo buildDetail(Ctx c) {
        GsTask task = c.task();
        GsVisitor visitor = task.getVisitorId() == null ? null : visitorMapper.selectById(task.getVisitorId());
        GsReviewDetailVo vo = new GsReviewDetailVo();
        GsReviewTaskVo row = baseRow(task, c.round(), c.steps(), visitor, c.sheet());
        row.setPendingCount(c.composed().missing().size());
        row.setTotal(c.composed().total());
        row.setAiFailedCount((int) c.items().stream().filter(i -> GsAnswerLayer.AI.equals(i.getLayer())
            && FinalAnswerComposer.JUDGE_FAILED.equals(i.getJudgeStatus())).count());
        vo.setTask(row);
        for (GsAuditStep s : c.steps()) {
            vo.getSteps().add(new GsReviewDetailVo.KeyName(s.getKey(), s.getName()));
        }
        boolean reviewing = REVIEW_STATUSES.contains(task.getStatus()) && task.getCurrentStep() != null;
        vo.setCurrentStep(reviewing ? task.getCurrentStep() : null);
        vo.setIsQcStep(reviewing && GsAuditFlow.isQcStep(c.steps(), task.getCurrentStep()));
        if (reviewing) {
            for (String t : GsAuditFlow.returnTargets(c.steps(), task.getCurrentStep())) {
                vo.getReturnTargets().add(new GsReviewDetailVo.KeyName(t, GsAuditFlow.targetName(c.steps(), t)));
            }
        }
        vo.setTotal(c.composed().total());
        vo.setMissing(new ArrayList<>(c.composed().missing()));

        Map<String, Map<String, GsAnswerItem>> byKey = new HashMap<>();
        for (GsAnswerItem it : c.items()) {
            byKey.computeIfAbsent(it.getQuestionKey(), k -> new HashMap<>()).put(it.getLayer(), it);
        }
        Map<String, List<GsReviewDetailVo.AttachmentRow>> attachments = attachmentsOf(c.sheet());
        Map<String, List<GsReviewDetailVo.DictationRow>> dictations = dictationsOf(c.sheet());
        Map<Long, String> operatorNames = new HashMap<>();
        if (GsSheetStatus.SUBMITTED.equals(c.sheet().getStatus()) && GsStaffGuard.isInternalStaff()) {
            var events = returns.flow(List.of(task.getTaskId())).getOrDefault(task.getTaskId(), List.of());
            var flow = GsReviewReturns.sheetFlow(task.getVisitorId(), events);
            row.setCkReadOnly(reviewReadOnly(task, flow));
            vo.setReturnHistory(GsReviewReturns.history(c.steps(), flow, id -> operatorNames.computeIfAbsent(id, this::operatorName)));
            if (row.isCkReadOnly()) {
                vo.getReturnTargets().clear();
            } else {
                var pending = GsReviewReturns.pending(row, c.steps(), events, LoginHelper.getUserId());
                if (pending != null) {
                    row.setPendingReturn(pending.visitorCorrection() || vo.getReturnHistory().isEmpty()
                        ? pending : vo.getReturnHistory().getFirst());
                }
            }
        }
        Set<String> visitorPath = AnswerProgress.visibleKeys(c.version().schema(), visitorAnswers(c.items()));
        Set<String> changedQuestions = data.changedQuestions(c.sheet());
        for (QuestionnaireSchema.Module m : c.version().schema().modules()) {
            GsReviewDetailVo.ModuleRow mr = new GsReviewDetailVo.ModuleRow();
            mr.setModuleKey(m.key);
            mr.setTitle(m.title);
            mr.setScore(c.composed().moduleScores().get(m.key));
            mr.setSkipped(c.composed().score().skippedModules().contains(m.key));
            vo.getModules().add(mr);
            for (QuestionnaireSchema.Question q : m.questions) {
                var result = c.composed().questions().get(q.key);
                GsReviewDetailVo.QuestionRow qr = questionRow(q, byKey.getOrDefault(q.key, Map.of()), result,
                    attachments.getOrDefault(q.key, List.of()), operatorNames);
                qr.setVisitorVisible(visitorPath.contains(q.key));
                qr.setChangedByVisitor(result.changedByVisitor() || changedQuestions.contains(q.key));
                qr.setDictations(new ArrayList<>(dictations.getOrDefault(q.key, List.of())));
                vo.getQuestions().add(qr);
            }
        }
        return vo;
    }

    private GsReviewDetailVo.QuestionRow questionRow(QuestionnaireSchema.Question q, Map<String, GsAnswerItem> layers,
                                                    FinalAnswerComposer.Final f, List<GsReviewDetailVo.AttachmentRow> attachments,
                                                    Map<Long, String> operatorNames) {
        GsReviewDetailVo.QuestionRow r = new GsReviewDetailVo.QuestionRow();
        r.setQuestionKey(q.key);
        r.setModuleKey(q.moduleKey);
        r.setTitle(q.title);
        r.setKind(q.kind);
        r.setScoreSource(q.scoreSource);
        r.setHiddenFromVisitor(q.hiddenFromVisitor);
        r.setScore(q.effectiveScore());
        for (QuestionnaireSchema.Option o : q.options) {
            GsReviewDetailVo.OptionRow or = new GsReviewDetailVo.OptionRow();
            or.setLabel(o.label());
            or.setValue(o.value());
            or.setScore(q.scored() ? o.score() : BigDecimal.ZERO);
            r.getOptions().add(or);
        }
        if ("rating".equals(q.kind)) {
            r.setMaxRating(q.maxRating);
        }
        GsReviewDetailVo.VisitorLayer vl = new GsReviewDetailVo.VisitorLayer();
        GsAnswerItem visitor = layers.get(GsAnswerLayer.VISITOR);
        vl.setValue(visitor == null ? null : GsReviewData.parse(visitor.getValue()));
        r.setVisitor(vl);
        GsAnswerItem ai = layers.get(GsAnswerLayer.AI);
        if (ai != null) {
            GsReviewDetailVo.AiLayer al = new GsReviewDetailVo.AiLayer();
            al.setStatus(ai.getJudgeStatus());
            Object v = GsReviewData.parse(ai.getValue());
            al.setJudged(judgedOf(v));
            al.setComment(ai.getComment());
            r.setAi(al);
        }
        GsAnswerItem ck = layers.get(GsAnswerLayer.CK);
        if (ck != null) {
            GsReviewDetailVo.CkLayer cl = new GsReviewDetailVo.CkLayer();
            Object v = GsReviewData.parse(ck.getValue());
            cl.setJudged(judgedOf(v));
            cl.setValue(v instanceof Map<?, ?> m ? m.get("value") : null);
            cl.setComment(ck.getComment());
            cl.setTime(ck.getUpdateTime() != null ? ck.getUpdateTime() : ck.getCreateTime());
            if (ck.getOperator() != null) {
                cl.setOperatorName(operatorNames.computeIfAbsent(ck.getOperator(), this::operatorName));
            }
            r.setCk(cl);
        }
        GsReviewDetailVo.FinalLayer fl = new GsReviewDetailVo.FinalLayer();
        fl.setValue(f.answer());
        fl.setJudged(f.judged());
        fl.setLayer(f.layer());
        r.setFinalValue(fl);
        r.setEarned(f.earned());
        r.setSkipped(f.skipped());
        r.setNeedsJudge(f.needsJudge());
        r.setAttachments(new ArrayList<>(attachments));
        return r;
    }

    private String operatorName(Long userId) {
        try {
            // 员工属于默认租户，切换到品牌租户后按租户过滤查不到，忽略租户只取显示名
            String name = TenantHelper.ignore(() -> userService.selectNicknameById(userId));
            return name == null ? String.valueOf(userId) : name;
        } catch (Exception e) {
            return String.valueOf(userId);
        }
    }

    private static BigDecimal judgedOf(Object v) {
        return v instanceof Map<?, ?> m && m.get("judged") instanceof Number n ? new BigDecimal(n.toString()) : null;
    }

    private Map<String, List<GsReviewDetailVo.AttachmentRow>> attachmentsOf(GsAnswerSheet sheet) {
        Map<String, List<GsReviewDetailVo.AttachmentRow>> r = new LinkedHashMap<>();
        for (GsAttachment a : attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
            .eq(GsAttachment::getSheetId, sheet.getSheetId())
            .in(GsAttachment::getStatus, GsAttachmentStatus.SAVED, GsAttachmentStatus.CLEARED)
            .orderByAsc(GsAttachment::getAttachmentId))) {
            GsReviewDetailVo.AttachmentRow row = new GsReviewDetailVo.AttachmentRow();
            row.setAttachmentId(a.getAttachmentId());
            row.setFileName(a.getFileName());
            row.setContentType(a.getContentType());
            row.setFileSize(a.getFileSize());
            boolean cleared = GsAttachmentStatus.CLEARED.equals(a.getStatus());
            row.setCleared(cleared);
            row.setPreviewUrl(cleared ? null : previewUrl(a));
            r.computeIfAbsent(a.getQuestionKey(), k -> new ArrayList<>()).add(row);
        }
        return r;
    }

    /** 当前承接人那份答卷的口述记录，按题分组，每题按时间倒序 */
    private Map<String, List<GsReviewDetailVo.DictationRow>> dictationsOf(GsAnswerSheet sheet) {
        Map<String, List<GsReviewDetailVo.DictationRow>> r = new LinkedHashMap<>();
        for (GsDictation d : dictationMapper.selectList(new LambdaQueryWrapper<GsDictation>()
            .eq(GsDictation::getSheetId, sheet.getSheetId())
            .orderByDesc(GsDictation::getCreateTime).orderByDesc(GsDictation::getDictationId))) {
            GsReviewDetailVo.DictationRow row = new GsReviewDetailVo.DictationRow();
            row.setDictationId(d.getDictationId());
            row.setStatus(d.getStatus());
            row.setTranscript(d.getTranscript());
            row.setOrganized(d.getOrganized());
            row.setDurationSec(d.getDurationSec());
            row.setCreateTime(d.getCreateTime());
            row.setAudioUrl(audioUrl(d));
            r.computeIfAbsent(d.getQuestionKey(), k -> new ArrayList<>()).add(row);
        }
        return r;
    }

    /** S3 为预签名地址（1 小时）；本地模式为员工端内容接口；存储模式与记录不一致时为空 */
    private String audioUrl(GsDictation d) {
        if (!"done".equals(d.getStatus()) || !store.mode().equals(d.getStore())) {
            return null;
        }
        String url = store.presignDownload(d.getObjectKey(), PREVIEW_TTL);
        return url != null ? url : "/gs/review/dictations/" + d.getDictationId() + "/content";
    }

    /** S3 为预签名地址（1 小时）；本地模式为员工端内容接口 */
    private String previewUrl(GsAttachment a) {
        if (!store.mode().equals(a.getStore())) {
            return null;
        }
        String url = store.presignDownload(a.getObjectKey(), PREVIEW_TTL);
        return url != null ? url : "/gs/review/attachments/" + a.getAttachmentId() + "/content";
    }

    // ---------------------------------------------------------------- 判定

    @Transactional(rollbackFor = Exception.class)
    public GsReviewDetailVo saveJudgements(Long taskId, GsJudgementBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = data.lockTask(taskId);
        requireReviewing(task);
        requireStep(task, bo.getStep());
        requireReviewer(task);
        Ctx c = context(task);
        boolean qcStep = GsAuditFlow.isQcStep(c.steps(), task.getCurrentStep());
        Map<String, QuestionnaireSchema.Question> questions = new HashMap<>();
        c.version().schema().questions().forEach(q -> questions.put(q.key, q));
        Map<String, GsAnswerItem> existing = new HashMap<>();
        for (GsAnswerItem it : c.items()) {
            if (GsAnswerLayer.CK.equals(it.getLayer())) {
                existing.put(it.getQuestionKey(), it);
            }
        }
        Long operator = LoginHelper.getUserId();
        Date now = new Date();
        Set<String> seen = new LinkedHashSet<>();
        for (GsJudgementBo.Item item : bo.getItems()) {
            QuestionnaireSchema.Question q = questions.get(item.getQuestionKey());
            if (q == null) {
                throw new ServiceException("题目不存在：" + item.getQuestionKey());
            }
            if (!seen.add(item.getQuestionKey())) {
                throw new ServiceException("题目重复：" + q.title);
            }
            if (item.getJudged() == null && item.getValue() == null) {
                // 只改备注：保留已有 CK 判定，没有 CK 层则要求先填判定得分
                if (StrUtil.isBlank(item.getComment())) {
                    throw new ServiceException("「" + q.title + "」没有填写判定得分或作答");
                }
                GsAnswerItem old = existing.get(q.key);
                if (old == null) {
                    throw new ServiceException("「" + q.title + "」请先填写判定得分");
                }
                itemMapper.update(null, new LambdaUpdateWrapper<GsAnswerItem>()
                    .eq(GsAnswerItem::getItemId, old.getItemId())
                    .set(GsAnswerItem::getComment, item.getComment())
                    .set(GsAnswerItem::getOperator, operator)
                    .set(GsAnswerItem::getUpdateTime, now));
                continue;
            }
            BigDecimal judged = item.getJudged();
            if (judged != null) {
                checkJudged(q, judged);
            }
            Object value = null;
            if (item.getValue() != null) {
                if (qcStep) {
                    throw new ServiceException("QC 步骤不能修改访问员作答");
                }
                if (AnswerValueValidator.isAttachmentKind(q.kind)) {
                    throw new ServiceException("「" + q.title + "」是附件题，不能修改作答");
                }
                value = AnswerValueValidator.normalize(q, item.getValue());
            }
            saveCk(c, existing.get(q.key), q, judged, value, item.getComment(), operator, now);
        }
        auditLogService.record(GsAuditLogService.BIZ_TASK, taskId, "judge", null,
            Map.of("step", task.getCurrentStep(), "questions", seen), null);
        return buildDetail(context(task));
    }

    public static void checkJudged(QuestionnaireSchema.Question q, BigDecimal judged) {
        if (!FinalAnswerComposer.judgeSource(q)) {
            throw new ServiceException("「" + q.title + "」不需要判定得分");
        }
        if (judged.signum() < 0 || judged.compareTo(q.score) > 0) {
            throw new ServiceException("「" + q.title + "」的判定得分须在 0 到 " + q.score.stripTrailingZeros().toPlainString() + " 之间");
        }
        if (judged.stripTrailingZeros().scale() > 2) {
            throw new ServiceException("「" + q.title + "」的判定得分最多 2 位小数");
        }
    }

    private void saveCk(Ctx c, GsAnswerItem old, QuestionnaireSchema.Question q, BigDecimal judged, Object value,
                        String comment, Long operator, Date now) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (old != null && GsReviewData.parse(old.getValue()) instanceof Map<?, ?> m) {
            m.forEach((k, v) -> merged.put(String.valueOf(k), v));
        }
        if (judged != null) {
            merged.put("judged", judged);
        }
        if (value != null) {
            merged.put("value", value);
        }
        String json = QuestionnaireJson.write(merged);
        if (old == null) {
            GsAnswerItem n = new GsAnswerItem();
            n.setTenantId(c.task().getTenantId());
            n.setSheetId(c.sheet().getSheetId());
            n.setTaskId(c.task().getTaskId());
            n.setQuestionKey(q.key);
            n.setLayer(GsAnswerLayer.CK);
            n.setValue(json);
            n.setComment(comment);
            n.setOperator(operator);
            n.setUpdateTime(now);
            itemMapper.insert(n);
        } else {
            itemMapper.update(null, new LambdaUpdateWrapper<GsAnswerItem>()
                .eq(GsAnswerItem::getItemId, old.getItemId())
                .set(GsAnswerItem::getValue, json)
                .set(comment != null, GsAnswerItem::getComment, comment)
                .set(GsAnswerItem::getOperator, operator)
                .set(GsAnswerItem::getUpdateTime, now));
        }
    }

    // ---------------------------------------------------------------- 通过与退回

    @Transactional(rollbackFor = Exception.class)
    public GsReviewResultVo pass(Long taskId, String step) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = data.lockTask(taskId);
        requireReviewing(task);
        requireStep(task, step);
        requireReviewer(task);
        List<GsAuditStep> steps = stepsOf(task);
        String next = GsAuditFlow.next(steps, step);
        if (next == null) {
            throw new ServiceException("审核步骤配置异常，请联系管理员");
        }
        if (GsAuditFlow.RELEASE.equals(next)) {
            // QC 步骤通过即放行
            StpUtil.checkPermission("gs:review:release");
            releaseService.releaseLocked(task, false);
            return new GsReviewResultVo(task.getStatus(), task.getCurrentStep());
        }
        if (GsAuditFlow.isFirst(steps, step)) {
            Ctx c = context(task);
            if (!c.composed().complete()) {
                throw new ServiceException(missingMessage(c));
            }
        }
        if (GsAuditFlow.find(steps, next) == null) {
            throw new ServiceException("审核步骤配置异常：找不到步骤 " + next);
        }
        moveToStep(task, steps, next, "pass", null);
        return new GsReviewResultVo(task.getStatus(), task.getCurrentStep());
    }

    @Transactional(rollbackFor = Exception.class)
    public GsReviewResultVo returnTask(Long taskId, GsReturnBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsTask task = data.lockTask(taskId);
        requireReviewing(task);
        requireStep(task, bo.getStep());
        requireReviewer(task);
        List<GsAuditStep> steps = stepsOf(task);
        String target = bo.getTarget();
        if (!GsAuditFlow.returnTargets(steps, bo.getStep()).contains(target)) {
            throw new ServiceException("当前步骤不能退回到该去向");
        }
        String reason = bo.getReason().trim();
        if (GsAuditFlow.VISITOR.equals(target)) {
            returnToVisitor(task, reason, bo.getQuestionKeys());
        } else {
            if (GsAuditFlow.find(steps, target) == null) {
                throw new ServiceException("审核步骤配置异常：找不到步骤 " + target);
            }
            moveToStep(task, steps, target, "return_step", reason);
        }
        return new GsReviewResultVo(task.getStatus(), task.getCurrentStep());
    }

    /** 只按访问员原答确定补正范围，CK 改答不能改变访问员收到的题。 */
    private static Map<String, Object> visitorAnswers(List<GsAnswerItem> items) {
        Map<String, Object> answers = new LinkedHashMap<>();
        for (GsAnswerItem item : items) {
            if (GsAnswerLayer.VISITOR.equals(item.getLayer())) {
                answers.put(item.getQuestionKey(), GsReviewData.parse(item.getValue()));
            }
        }
        return answers;
    }

    private void returnToVisitor(GsTask task, String reason, List<String> questionKeys) {
        GsAnswerSheet sheet = data.sheetOf(task);
        if (sheet == null) {
            throw new ServiceException("任务尚未提交作答");
        }
        QuestionnaireSchema schema = data.version(task.getVersionId()).schema();
        List<GsAnswerItem> items = data.itemsBySheet(List.of(sheet.getSheetId())).getOrDefault(sheet.getSheetId(), List.of());
        String pending = AnswerProgress.forReturn(schema, visitorAnswers(items), questionKeys);
        int rows = sheetMapper.update(null, new LambdaUpdateWrapper<GsAnswerSheet>()
            .eq(GsAnswerSheet::getSheetId, sheet.getSheetId())
            .eq(GsAnswerSheet::getStatus, GsSheetStatus.SUBMITTED)
            .set(GsAnswerSheet::getStatus, GsSheetStatus.RETURNED)
            .set(GsAnswerSheet::getPendingQuestions, pending)
            .set(GsAnswerSheet::getCompletedCount, 0)
            .set(GsAnswerSheet::getReturnReason, reason));
        if (rows == 0) {
            throw new ServiceException(GsTaskTransitionService.STALE);
        }
        transitionService.moveReview(task, GsTaskStatus.RETURNED, null, null, null, "return_visitor", reason);
        // gs_visitor 是平台级表，带条件原子加一
        visitorMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getVisitorId, task.getVisitorId())
            .setSql("returned_count = returned_count + 1"));
        auditLogService.record(GsAuditLogService.BIZ_SHEET, sheet.getSheetId(), "return",
            Map.of("status", GsSheetStatus.SUBMITTED),
            Map.of("status", GsSheetStatus.RETURNED, "questionKeys", questionKeys), reason);
        GsVisitor visitor = visitorMapper.selectById(task.getVisitorId());
        if (visitor != null && GsVisitorConstants.STATUS_DISABLED.equals(visitor.getStatus())) {
            // 仍保留退回应答和原因，但停用账号不能补正，直接交回调度。
            transitionService.withdrawAfterDeactivation(task, "退回访问员时账号已停用：" + reason);
        } else {
            notifyService.taskReturned(visitor, task, reason);
        }
    }

    /** 移到某审核步骤：状态按步骤口径重算；进入 QC 步骤时按快照比例抽样，离开 QC 时清除抽中标记 */
    private void moveToStep(GsTask task, List<GsAuditStep> steps, String stepKey, String action, String reason) {
        String status = GsAuditFlow.taskStatus(steps, stepKey);
        Boolean sampled = null;
        if (GsTaskStatus.QC.equals(status) && !GsTaskStatus.QC.equals(task.getStatus())) {
            GsRound round = data.roundOf(task);
            sampled = GsAuditFlow.sampled(task.getTaskId(), GsAuditFlow.sampleRate(round == null ? null : round.getConfigSnapshot()));
        } else if (!GsTaskStatus.QC.equals(status)) {
            sampled = false;
        }
        transitionService.moveReview(task, status, stepKey, sampled, null, action, reason);
    }

    // ---------------------------------------------------------------- 报告版本

    public List<GsReportVersionVo> reports(Long taskId) {
        GsTenantGuard.requireBrandTenant();
        data.requireTask(taskId);
        List<GsReportVersionVo> list = new ArrayList<>();
        for (GsReportVersion r : reportMapper.selectList(new LambdaQueryWrapper<GsReportVersion>()
            .eq(GsReportVersion::getTaskId, taskId).orderByAsc(GsReportVersion::getVersionNo))) {
            GsReportVersionVo vo = new GsReportVersionVo();
            vo.setReportId(r.getReportId());
            vo.setVersionNo(r.getVersionNo());
            vo.setSource(r.getSource());
            vo.setTotal(r.getTotal());
            vo.setModuleScores(QuestionnaireJson.read(r.getModuleScores()));
            vo.setCreateTime(r.getCreateTime());
            list.add(vo);
        }
        return list;
    }

    // ---------------------------------------------------------------- 公共

    private List<GsAuditStep> stepsOf(GsTask task) {
        GsRound round = data.roundOf(task);
        return GsAuditFlow.parseSteps(round == null ? null : round.getConfigSnapshot());
    }

    private static boolean reviewReadOnly(GsTask task, List<GsAuditLog> flow) {
        if (GsTaskStatus.QC.equals(task.getStatus())) {
            return !StpUtil.hasPermission("gs:review:release");
        }
        return GsTaskStatus.SCORING.equals(task.getStatus()) && GsReviewReturns.readOnly(flow, LoginHelper.getUserId());
    }

    /** 已锁定任务并核实当前步骤，所有写入口都按实时身份复查。 */
    private void requireReviewer(GsTask task) {
        if (GsTaskStatus.QC.equals(task.getStatus())) {
            if (!StpUtil.hasPermission("gs:review:release")) {
                throw new ServiceException("当前步骤仅限 QC 处理");
            }
        } else {
            returns.requireOwner(task);
        }
    }

    private static void requireReviewing(GsTask task) {
        if (!REVIEW_STATUSES.contains(task.getStatus()) || task.getCurrentStep() == null) {
            throw new ServiceException("任务当前不在审核中");
        }
    }

    private static void requireStep(GsTask task, String step) {
        if (step == null || !step.equals(task.getCurrentStep())) {
            throw new ServiceException(GsTaskTransitionService.STALE);
        }
    }

    /** 列出缺判定的题（最多列 20 项） */
    static String missingMessage(Ctx c) {
        return missingMessage(c.version().schema(), c.composed().missing());
    }

    public static String missingMessage(QuestionnaireSchema schema, List<String> missing) {
        Map<String, String> titles = new HashMap<>();
        schema.questions().forEach(q -> titles.put(q.key, q.title));
        List<String> names = missing.stream().limit(MAX_LISTED_MISSING).map(k -> "「" + titles.getOrDefault(k, k) + "」").toList();
        return "以下 " + missing.size() + " 题缺少判定得分：" + String.join("、", names) + (missing.size() > MAX_LISTED_MISSING ? " 等" : "");
    }
}
