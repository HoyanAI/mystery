package org.dromara.gs.appeal.service;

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
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.appeal.GsAppealAdjuster;
import org.dromara.gs.appeal.GsAppealRules;
import org.dromara.gs.appeal.GsAppealStateMachine;
import org.dromara.gs.appeal.GsAppealStateMachine.Action;
import org.dromara.gs.appeal.GsAppealStateMachine.Actor;
import org.dromara.gs.appeal.GsAppealStatus;
import org.dromara.gs.appeal.domain.GsAppeal;
import org.dromara.gs.appeal.domain.bo.GsAppealAdjustBo;
import org.dromara.gs.appeal.domain.bo.GsAppealCloseBo;
import org.dromara.gs.appeal.domain.bo.GsAppealNoteBo;
import org.dromara.gs.appeal.domain.bo.GsAppealQueryBo;
import org.dromara.gs.appeal.domain.bo.GsAppealSubmitBo;
import org.dromara.gs.appeal.domain.vo.GsAppealDetailVo;
import org.dromara.gs.appeal.domain.vo.GsAppealPreviewVo;
import org.dromara.gs.appeal.domain.vo.GsAppealVo;
import org.dromara.gs.appeal.mapper.GsAppealMapper;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.customer.domain.GsCustomerProfile;
import org.dromara.gs.customer.mapper.GsCustomerProfileMapper;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.report.GsReportRules;
import org.dromara.gs.report.domain.vo.GsReportDetailVo;
import org.dromara.gs.report.service.GsReportAccess;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.review.service.GsReportVersionWriter;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * 申诉：发起、核查、裁定（驳回、改分）、撤回、确认、关闭。
 * <ul>
 * <li>每个转移都是带当前状态条件的更新，影响行数为 0 报“状态已变化，请刷新”，并写审计（业务类型 appeal）；</li>
 * <li>改分在一个事务里：先占住工单行（带 pending_am 条件的更新）、再锁任务行，写申诉层、重新合成计分、
 * 插入新报告版本；任务状态、结算条目、访问员统计都不动；</li>
 * <li>员工须已切换到品牌租户；客户按门店范围；访问员由 {@link GsReportAccess#scope()} 直接拒绝。</li>
 * </ul>
 *
 * @author jin
 */
@Service
@RequiredArgsConstructor
public class GsAppealService {

    public static final String NOT_FOUND = "申诉不存在";
    public static final String NOT_SUBMITTER = "仅申诉发起人可以执行该操作";
    public static final String SOURCE_APPEAL = "appeal";

    private final GsAppealMapper appealMapper;
    private final GsReportAccess access;
    private final GsReviewData data;
    private final GsReportVersionWriter versionWriter;
    private final GsReportVersionMapper reportMapper;
    private final GsAnswerItemMapper itemMapper;
    private final GsCustomerProfileMapper profileMapper;
    private final GsAuditLogService auditLogService;
    private final GsAuditLogMapper auditLogMapper;
    private final GsNotifyService notifyService;
    private final UserService userService;

    // ---------------------------------------------------------------- 发起

    /** 客户发起申诉 */
    @Transactional(rollbackFor = Exception.class)
    public GsAppealVo submit(GsAppealSubmitBo bo) {
        GsReportAccess.Scope scope = access.scope();
        if (scope.staff()) {
            throw new ServiceException(GsAppealRules.STAFF_CANNOT);
        }
        String content = GsAppealRules.requireText(bo.getContent(), "申诉内容", GsAppealRules.MAX_CONTENT);
        GsTask task = access.requireReleasedTask(bo.getTaskId(), scope);
        GsRound round = data.roundOf(task);
        Date windowEnd = windowEnd(task, round);
        GsAppeal open = openOf(task.getTaskId());
        String reason = GsAppealRules.cannotAppealReason(false, customerPermitted(), open != null, windowEnd, new Date());
        if (reason != null) {
            throw new ServiceException(reason);
        }
        GsAppeal a = new GsAppeal();
        a.setTenantId(task.getTenantId());
        a.setTaskId(task.getTaskId());
        a.setRoundId(task.getRoundId());
        a.setStoreId(task.getStoreId());
        a.setStoreCode(task.getStoreCode());
        a.setStoreName(task.getStoreName());
        a.setReportVersionNo(latestVersionNo(task.getTaskId()));
        a.setContent(content);
        a.setStatus(GsAppealStatus.SUBMITTED);
        a.setSubmitter(LoginHelper.getUserId());
        a.setSubmitTime(new Date());
        try {
            appealMapper.insert(a);
        } catch (DuplicateKeyException e) {
            throw new ServiceException(GsAppealRules.HAS_OPEN);
        }
        auditLogService.record(GsAuditLogService.BIZ_APPEAL, a.getAppealId(), "submit", null,
            Map.of("status", a.getStatus(), "taskId", a.getTaskId(), "reportVersionNo", a.getReportVersionNo()), null);
        return toVo(a, round, new NameCache(false));
    }

    // ---------------------------------------------------------------- 状态流转

    /** 客户撤回（已提交、营运核查中） */
    @Transactional(rollbackFor = Exception.class)
    public void withdraw(Long id) {
        GsReportAccess.Scope scope = access.scope();
        GsAppeal wa = requireVisible(id, scope);
        requireSubmitter(wa, scope);
        close(wa, Action.WITHDRAW, actorOf(scope), GsAppealRules.CLOSE_WITHDRAW, "withdraw");
    }

    /** 客户确认结案（已驳回、已改分） */
    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long id) {
        GsReportAccess.Scope scope = access.scope();
        GsAppeal ca = requireVisible(id, scope);
        requireSubmitter(ca, scope);
        close(ca, Action.CONFIRM, actorOf(scope), GsAppealRules.CLOSE_CONFIRM, "confirm");
    }

    /** 员工直接关闭（任何未关闭状态），原因必填 */
    @Transactional(rollbackFor = Exception.class)
    public void closeByStaff(Long id, GsAppealCloseBo bo) {
        GsAppeal a = requireVisible(id, requireStaff());
        String reason = GsAppealRules.requireText(bo.getReason(), "关闭原因", GsAppealRules.MAX_NOTE);
        close(a, Action.CLOSE, Actor.STAFF, reason, "close");
    }

    /** 客户的撤回与确认只允许发起人本人（员工另由状态机拒绝） */
    private static void requireSubmitter(GsAppeal a, GsReportAccess.Scope scope) {
        if (!scope.staff() && !a.getSubmitter().equals(LoginHelper.getUserId())) {
            throw new ServiceException(NOT_SUBMITTER);
        }
    }

    /** 员工与客户的身份由登录账号决定，状态机再校验该操作是否归这个身份 */
    private static Actor actorOf(GsReportAccess.Scope scope) {
        return scope.staff() ? Actor.STAFF : Actor.CUSTOMER;
    }

    private void close(GsAppeal a, Action action, Actor actor, String reason, String auditAction) {
        String to = GsAppealStateMachine.require(a.getStatus(), action, actor);
        Long operator = LoginHelper.getUserId();
        Date now = new Date();
        move(a, to, w -> w.set(GsAppeal::getCloseReason, reason).set(GsAppeal::getClosedBy, operator)
            .set(GsAppeal::getClosedTime, now));
        audit(a, auditAction, to, reason, null);
    }

    /** 员工受理：已提交 → 营运核查中 */
    @Transactional(rollbackFor = Exception.class)
    public void accept(Long id) {
        GsAppeal a = requireVisible(id, requireStaff());
        String to = GsAppealStateMachine.require(a.getStatus(), Action.ACCEPT, Actor.STAFF);
        Long operator = LoginHelper.getUserId();
        move(a, to, w -> w.set(GsAppeal::getOpsBy, operator));
        audit(a, "accept", to, null, null);
    }

    /** 核查完成：营运核查中 → 待 AM 裁定，备注可选 */
    @Transactional(rollbackFor = Exception.class)
    public void check(Long id, GsAppealNoteBo bo) {
        GsAppeal a = requireVisible(id, requireStaff());
        String note = GsAppealRules.optionalText(bo.getNote(), "核查备注", GsAppealRules.MAX_NOTE);
        String to = GsAppealStateMachine.require(a.getStatus(), Action.CHECK, Actor.STAFF);
        Long operator = LoginHelper.getUserId();
        Date now = new Date();
        move(a, to, w -> w.set(note != null, GsAppeal::getOpsNote, note).set(GsAppeal::getOpsBy, operator).set(GsAppeal::getOpsTime, now));
        audit(a, "check", to, note, null);
    }

    /** 驳回：待 AM 裁定 → 已驳回，原因必填，提交后通知发起人 */
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id, GsAppealNoteBo bo) {
        GsAppeal a = requireVisible(id, requireStaff());
        String note = GsAppealRules.requireText(bo.getNote(), "驳回原因", GsAppealRules.MAX_NOTE);
        String to = GsAppealStateMachine.require(a.getStatus(), Action.REJECT, Actor.STAFF);
        Long operator = LoginHelper.getUserId();
        Date now = new Date();
        move(a, to, w -> w.set(GsAppeal::getDecisionNote, note).set(GsAppeal::getDecidedBy, operator)
            .set(GsAppeal::getDecidedTime, now));
        audit(a, "reject", to, note, null);
        GsTask task = data.requireTask(a.getTaskId());
        notifyDecided(a, task, false, note, null, null);
    }

    private void move(GsAppeal a, String to, Consumer<LambdaUpdateWrapper<GsAppeal>> sets) {
        LambdaUpdateWrapper<GsAppeal> w = new LambdaUpdateWrapper<GsAppeal>()
            .eq(GsAppeal::getAppealId, a.getAppealId()).eq(GsAppeal::getStatus, a.getStatus())
            .set(GsAppeal::getStatus, to);
        sets.accept(w);
        if (appealMapper.update(null, w) == 0) {
            throw new ServiceException(GsTaskTransitionService.STALE);
        }
    }

    private void audit(GsAppeal a, String action, String to, String reason, Map<String, Object> extra) {
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", to);
        if (extra != null) {
            after.putAll(extra);
        }
        auditLogService.record(GsAuditLogService.BIZ_APPEAL, a.getAppealId(), action, Map.of("status", a.getStatus()), after, reason);
    }

    // ---------------------------------------------------------------- 改分与预览

    /** 改分预览：同样的合成与计分，不写库 */
    public GsAppealPreviewVo preview(Long id, GsAppealAdjustBo bo) {
        GsAppeal a = requireVisible(id, requireStaff());
        GsAppealStateMachine.require(a.getStatus(), Action.ADJUST, Actor.STAFF);
        GsTask task = data.requireTask(a.getTaskId());
        GsReportVersionWriter.Source src = versionWriter.load(task);
        QuestionnaireSchema schema = src.version().schema();
        List<GsAppealAdjuster.Change> changes = GsAppealAdjuster.validate(schema, bo.getItems());
        GsReportVersion current = originalReport(a);
        Map<String, List<FinalAnswerComposer.LayerItem>> layers = GsAppealAdjuster.overlay(GsReviewData.layers(src.items()),
            GsAppealAdjuster.existingAppealValues(src.items()), changes, System.currentTimeMillis());
        FinalAnswerComposer.Result next = FinalAnswerComposer.compose(schema, layers, src.version().scoreMode());
        GsAppealAdjuster.requireComplete(schema, next);
        return buildPreview(schema, current, next, changes, GsReportRules.passLineOf(roundSnapshot(task)));
    }

    private GsReportVersion originalReport(GsAppeal appeal) {
        GsReportVersion report = reportMapper.selectOne(new LambdaQueryWrapper<GsReportVersion>()
            .eq(GsReportVersion::getTaskId, appeal.getTaskId())
            .eq(GsReportVersion::getVersionNo, appeal.getReportVersionNo()), false);
        if (report == null) {
            throw new ServiceException("申诉对应的报告版本不存在");
        }
        return report;
    }

    static GsAppealPreviewVo buildPreview(QuestionnaireSchema schema, GsReportVersion current,
                                          FinalAnswerComposer.Result next, List<GsAppealAdjuster.Change> changes,
                                          BigDecimal passLine) {
        GsAppealPreviewVo vo = new GsAppealPreviewVo();
        vo.setPassLine(passLine);
        vo.setCurrentTotal(current.getTotal());
        vo.setTotal(decimal(next.total()));
        vo.setCurrentPassed(GsReportRules.isPassed(vo.getCurrentTotal(), passLine));
        vo.setPassed(GsReportRules.isPassed(vo.getTotal(), passLine));
        Set<String> changed = new java.util.HashSet<>();
        changes.forEach(c -> changed.add(c.questionKey()));
        var previousModules = QuestionnaireJson.read(current.getModuleScores());
        var previousQuestions = QuestionnaireJson.read(current.getQuestionScores());
        for (QuestionnaireSchema.Module m : schema.modules()) {
            GsAppealPreviewVo.ModuleRow mr = new GsAppealPreviewVo.ModuleRow();
            mr.setModuleKey(m.key);
            mr.setTitle(m.title);
            var previousModule = previousModules == null ? null : previousModules.path(m.key);
            mr.setCurrentScore(previousModule != null && previousModule.isNumber() ? previousModule.decimalValue() : null);
            mr.setScore(decimal(next.moduleScores().get(m.key)));
            vo.getModules().add(mr);
            for (QuestionnaireSchema.Question q : m.questions) {
                FinalAnswerComposer.Final nf = next.questions().get(q.key);
                GsAppealPreviewVo.QuestionRow qr = new GsAppealPreviewVo.QuestionRow();
                qr.setQuestionKey(q.key);
                qr.setTitle(q.title);
                qr.setMaxScore(q.effectiveScore());
                var previousQuestion = previousQuestions == null ? null : previousQuestions.path(q.key);
                qr.setCurrentEarned(previousQuestion != null && previousQuestion.isNumber() ? previousQuestion.doubleValue() : null);
                qr.setEarned(nf == null ? null : nf.earned());
                qr.setAnswer(nf == null ? null : nf.answer());
                qr.setJudged(nf == null ? null : nf.judged());
                qr.setSkipped(nf != null && nf.skipped());
                qr.setChanged(changed.contains(q.key));
                vo.getQuestions().add(qr);
            }
        }
        return vo;
    }

    /**
     * AM 改分：待 AM 裁定 → 已改分，生成新的报告版本。任务状态、结算条目、访问员统计都不变
     */
    @Transactional(rollbackFor = Exception.class)
    public GsAppealDetailVo adjust(Long id, GsAppealAdjustBo bo) {
        GsReportAccess.Scope scope = requireStaff();
        GsAppeal a = requireVisible(id, scope);
        String note = GsAppealRules.requireText(bo.getNote(), "裁定说明", GsAppealRules.MAX_NOTE);
        GsAppealStateMachine.require(a.getStatus(), Action.ADJUST, Actor.STAFF);
        // 先占住工单行：带状态条件的空更新取得行锁，并发的第二次改分在这里失败
        int rows = appealMapper.update(null, new LambdaUpdateWrapper<GsAppeal>()
            .eq(GsAppeal::getAppealId, id).eq(GsAppeal::getStatus, GsAppealStatus.PENDING_AM).setSql("status = status"));
        if (rows == 0) {
            throw new ServiceException(GsTaskTransitionService.STALE);
        }
        GsTask task = data.lockTask(a.getTaskId());
        GsReportVersionWriter.Source before = versionWriter.load(task);
        QuestionnaireSchema schema = before.version().schema();
        List<GsAppealAdjuster.Change> changes = GsAppealAdjuster.validate(schema, bo.getItems());
        GsReportVersion previous = originalReport(a);

        Long operator = LoginHelper.getUserId();
        Date now = new Date();
        writeAppealLayer(task, before, changes, operator, now);

        GsReportVersionWriter.Source after = versionWriter.load(task);
        FinalAnswerComposer.Result c = versionWriter.compose(after);
        GsAppealAdjuster.requireComplete(schema, c);
        GsReportVersion report;
        try {
            report = versionWriter.insert(task, after.version(), c, SOURCE_APPEAL, id);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("报告版本冲突，请重试");
        }
        int newVersionNo = report.getVersionNo();
        move(a, GsAppealStatus.ADJUSTED, w -> w.set(GsAppeal::getDecisionNote, note).set(GsAppeal::getDecidedBy, operator)
            .set(GsAppeal::getDecidedTime, now).set(GsAppeal::getNewVersionNo, newVersionNo));
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("newVersionNo", newVersionNo);
        extra.put("previousTotal", previous.getTotal());
        extra.put("total", c.total());
        extra.put("questions", changes.stream().map(GsAppealAdjuster.Change::questionKey).toList());
        audit(a, "adjust", GsAppealStatus.ADJUSTED, note, extra);
        notifyDecided(a, task, true, note, report.getTotal(), newVersionNo);
        return detail(id);
    }

    /** 写入或更新申诉层：同题已有申诉层则合并更新 */
    private void writeAppealLayer(GsTask task, GsReportVersionWriter.Source src, List<GsAppealAdjuster.Change> changes,
                                  Long operator, Date now) {
        Map<String, GsAnswerItem> existing = new HashMap<>();
        for (GsAnswerItem it : src.items()) {
            if (GsAnswerLayer.APPEAL.equals(it.getLayer())) {
                existing.put(it.getQuestionKey(), it);
            }
        }
        for (GsAppealAdjuster.Change c : changes) {
            GsAnswerItem old = existing.get(c.questionKey());
            Object oldValue = old == null ? null : GsReviewData.parse(old.getValue());
            String json = QuestionnaireJson.write(GsAppealAdjuster.merge(oldValue, c));
            if (old == null) {
                GsAnswerItem n = new GsAnswerItem();
                n.setTenantId(task.getTenantId());
                n.setSheetId(src.sheet().getSheetId());
                n.setTaskId(task.getTaskId());
                n.setQuestionKey(c.questionKey());
                n.setLayer(GsAnswerLayer.APPEAL);
                n.setValue(json);
                n.setComment(c.comment());
                n.setOperator(operator);
                n.setUpdateTime(now);
                itemMapper.insert(n);
            } else {
                itemMapper.update(null, new LambdaUpdateWrapper<GsAnswerItem>()
                    .eq(GsAnswerItem::getItemId, old.getItemId())
                    .set(GsAnswerItem::getValue, json)
                    .set(c.comment() != null, GsAnswerItem::getComment, c.comment())
                    .set(GsAnswerItem::getOperator, operator)
                    .set(GsAnswerItem::getUpdateTime, now));
            }
        }
    }

    private void notifyDecided(GsAppeal a, GsTask task, boolean adjusted, String note, BigDecimal newTotal, Integer newVersionNo) {
        try {
            String email = TenantHelper.ignore(() -> userService.selectEmailById(a.getSubmitter()));
            notifyService.appealDecided(email, task, a.getAppealId(), adjusted, note, newTotal, newVersionNo);
        } catch (Exception e) {
            // 通知失败不影响裁定
            org.slf4j.LoggerFactory.getLogger(GsAppealService.class).warn("申诉 {} 裁定通知失败：{}", a.getAppealId(), e.getMessage());
        }
    }

    // ---------------------------------------------------------------- 查询

    /** 分页列表：员工不限门店，客户只看授权门店 */
    public TableDataInfo<GsRoundOptionVo> roundOptions(String keyword, PageQuery pageQuery) {
        GsReportAccess.Scope scope = access.scope();
        if (scope.empty()) {
            return TableDataInfo.build(List.of());
        }
        String namePattern = StrUtil.isBlank(keyword) ? null : "%" + keyword + "%";
        return TableDataInfo.build(appealMapper.selectRoundOptions(pageQuery.build(), scope.storeIds(), namePattern));
    }

    public TableDataInfo<GsAppealVo> list(GsAppealQueryBo bo, PageQuery pageQuery) {
        GsReportAccess.Scope scope = access.scope();
        if (scope.empty()) {
            return TableDataInfo.build(new ArrayList<GsAppealVo>());
        }
        Page<GsAppeal> page = appealMapper.selectPage(pageQuery.build(), new LambdaQueryWrapper<GsAppeal>()
            .in(scope.storeIds() != null, GsAppeal::getStoreId, scope.storeIds())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsAppeal::getStatus, bo.getStatus())
            .eq(bo.getRoundId() != null, GsAppeal::getRoundId, bo.getRoundId())
            .like(StrUtil.isNotBlank(bo.getStoreCode()), GsAppeal::getStoreCode, bo.getStoreCode())
            .orderByDesc(GsAppeal::getSubmitTime).orderByDesc(GsAppeal::getAppealId));
        NameCache names = new NameCache(scope.staff());
        Map<Long, GsRound> rounds = new HashMap<>();
        List<GsAppealVo> rows = new ArrayList<>();
        for (GsAppeal a : page.getRecords()) {
            GsRound r = a.getRoundId() == null ? null : rounds.computeIfAbsent(a.getRoundId(), data::roundOfId);
            rows.add(toVo(a, r, names));
        }
        TableDataInfo<GsAppealVo> info = TableDataInfo.build(rows);
        info.setTotal(page.getTotal());
        return info;
    }

    /** 详情：工单字段、处理记录、可执行操作；员工另带可调整题目列表 */
    public GsAppealDetailVo detail(Long id) {
        GsReportAccess.Scope scope = access.scope();
        GsAppeal a = requireVisible(id, scope);
        boolean staff = scope.staff();
        NameCache names = new NameCache(staff);
        GsRound round = a.getRoundId() == null ? null : data.roundOfId(a.getRoundId());
        GsAppealDetailVo vo = new GsAppealDetailVo();
        copy(toVo(a, round, names), vo);
        Actor actor = staff ? Actor.STAFF : Actor.CUSTOMER;
        for (Action act : GsAppealStateMachine.allowed(a.getStatus(), actor)) {
            boolean own = staff || a.getSubmitter().equals(LoginHelper.getUserId());
            if (!own && (act == Action.WITHDRAW || act == Action.CONFIRM)) {
                continue;
            }
            vo.getActions().add(act.name().toLowerCase());
        }
        vo.setLogs(logs(a, staff, names));
        if (staff) {
            GsTask task = data.requireTask(a.getTaskId());
            vo.setAdjustable(adjustable(task));
        }
        return vo;
    }

    private List<GsAppealDetailVo.LogRow> logs(GsAppeal a, boolean staff, NameCache names) {
        List<GsAppealDetailVo.LogRow> rows = new ArrayList<>();
        List<GsAuditLog> logs = auditLogMapper.selectList(new LambdaQueryWrapper<GsAuditLog>()
            .eq(GsAuditLog::getBizType, GsAuditLogService.BIZ_APPEAL).eq(GsAuditLog::getBizId, a.getAppealId())
            .orderByAsc(GsAuditLog::getOperTime).orderByAsc(GsAuditLog::getLogId));
        for (GsAuditLog l : logs) {
            GsAppealDetailVo.LogRow r = new GsAppealDetailVo.LogRow();
            r.setAction(l.getAction());
            r.setFromStatus(statusOf(l.getBeforeValue()));
            r.setToStatus(statusOf(l.getAfterValue()));
            // 客户看不到核查（受理、核查完成）的备注
            r.setReason(!staff && ("check".equals(l.getAction()) || "accept".equals(l.getAction())) ? null : l.getReason());
            r.setOperTime(l.getOperTime());
            if (staff || (l.getOperator() != null && l.getOperator().equals(a.getSubmitter()))) {
                r.setOperatorName(names.of(l.getOperator()));
            } else {
                r.setOperatorName("平台");
            }
            rows.add(r);
        }
        return rows;
    }

    private static String statusOf(String json) {
        if (json == null) {
            return null;
        }
        Object s = GsReviewData.parse(json);
        return s instanceof Map<?, ?> m && m.get("status") != null ? String.valueOf(m.get("status")) : null;
    }

    private List<GsAppealDetailVo.QuestionRow> adjustable(GsTask task) {
        GsReportVersionWriter.Source src = versionWriter.load(task);
        FinalAnswerComposer.Result c = versionWriter.compose(src);
        Map<String, Object> existing = GsAppealAdjuster.existingAppealValues(src.items());
        Map<String, GsAnswerItem> appealItems = new HashMap<>();
        for (GsAnswerItem it : src.items()) {
            if (GsAnswerLayer.APPEAL.equals(it.getLayer())) {
                appealItems.put(it.getQuestionKey(), it);
            }
        }
        List<GsAppealDetailVo.QuestionRow> rows = new ArrayList<>();
        for (QuestionnaireSchema.Module m : src.version().schema().modules()) {
            for (QuestionnaireSchema.Question q : m.questions) {
                FinalAnswerComposer.Final f = c.questions().get(q.key);
                GsAppealDetailVo.QuestionRow r = new GsAppealDetailVo.QuestionRow();
                r.setQuestionKey(q.key);
                r.setModuleKey(m.key);
                r.setModuleTitle(m.title);
                r.setTitle(q.title);
                r.setKind(q.kind);
                r.setScoreSource(q.scoreSource);
                r.setMaxScore(q.effectiveScore());
                for (QuestionnaireSchema.Option o : q.options) {
                    GsAppealDetailVo.OptionRow or = new GsAppealDetailVo.OptionRow();
                    or.setLabel(o.label());
                    or.setValue(o.value());
                    or.setScore(q.scored() ? o.score() : BigDecimal.ZERO);
                    r.getOptions().add(or);
                }
                if ("rating".equals(q.kind)) {
                    r.setMaxRating(q.maxRating);
                }
                r.setAnswer(f.answer());
                r.setJudged(f.judged());
                r.setEarned(f.earned());
                r.setLayer(f.layer());
                r.setSkipped(f.skipped());
                r.setNeedsJudge(f.needsJudge());
                r.setJudgeEditable(FinalAnswerComposer.judgeSource(q));
                r.setValueEditable(!org.dromara.gs.questionnaire.engine.AnswerValueValidator.isAttachmentKind(q.kind));
                Object av = existing.get(q.key);
                r.setAppealAdjusted(av != null);
                if (av instanceof Map<?, ?> am) {
                    r.setAppealJudged(am.get("judged") instanceof Number n ? new BigDecimal(n.toString()) : null);
                    r.setAppealValue(am.get("value"));
                }
                GsAnswerItem ai = appealItems.get(q.key);
                r.setAppealComment(ai == null ? null : ai.getComment());
                rows.add(r);
            }
        }
        return rows;
    }

    // ---------------------------------------------------------------- 报告详情里的申诉信息

    /**
     * 报告详情的 appeal 字段。员工 canAppeal 恒为 false、reason 为“仅客户账号可以发起申诉”，但仍返回未关闭申诉信息
     */
    public GsReportDetailVo.AppealInfo reportInfo(GsTask task, GsRound round, GsReportAccess.Scope scope) {
        GsAppeal open = openOf(task.getTaskId());
        Date windowEnd = windowEnd(task, round);
        boolean permitted = !scope.staff() && customerPermitted();
        String reason = GsAppealRules.cannotAppealReason(scope.staff(), permitted, open != null, windowEnd, new Date());
        GsReportDetailVo.AppealInfo info = new GsReportDetailVo.AppealInfo();
        info.setCanAppeal(reason == null);
        info.setReason(reason);
        info.setOpenAppealId(open == null ? null : open.getAppealId());
        info.setOpenStatus(open == null ? null : open.getStatus());
        info.setWindowEnd(windowEnd);
        return info;
    }

    // ---------------------------------------------------------------- 内部

    /** 员工身份检查（访问员、未登录由 scope 直接报错；员工须在品牌租户） */
    private GsReportAccess.Scope requireStaff() {
        GsReportAccess.Scope scope = access.scope();
        if (!scope.staff()) {
            throw new ServiceException("仅员工可以执行该操作");
        }
        return scope;
    }

    /** 读取申诉并检查门店范围；不存在与越权用同一句话 */
    private GsAppeal requireVisible(Long id, GsReportAccess.Scope scope) {
        GsAppeal a = id == null || scope.empty() ? null : appealMapper.selectById(id);
        if (a == null || !scope.allows(a.getStoreId())) {
            throw new ServiceException(NOT_FOUND);
        }
        return a;
    }

    private GsAppeal openOf(Long taskId) {
        return appealMapper.selectOne(new LambdaQueryWrapper<GsAppeal>()
            .eq(GsAppeal::getTaskId, taskId).ne(GsAppeal::getStatus, GsAppealStatus.CLOSED), false);
    }

    private int latestVersionNo(Long taskId) {
        List<GsReportVersion> last = reportMapper.selectList(new LambdaQueryWrapper<GsReportVersion>()
            .select(GsReportVersion::getVersionNo).eq(GsReportVersion::getTaskId, taskId)
            .orderByDesc(GsReportVersion::getVersionNo).last("limit 1"));
        if (last.isEmpty()) {
            throw new ServiceException(GsReportAccess.NOT_FOUND);
        }
        return last.get(0).getVersionNo();
    }

    /** 客户是否有发起申诉的权限：权限码加资料里的开关（没有资料行按默认开） */
    private boolean customerPermitted() {
        if (!StpUtil.hasPermission("gs:appeal:submit")) {
            return false;
        }
        GsCustomerProfile p = profileMapper.selectById(LoginHelper.getUserId());
        return p == null || p.getAppealAllowed() == null || "1".equals(p.getAppealAllowed());
    }

    private String roundSnapshot(GsTask task) {
        GsRound round = data.roundOf(task);
        return round == null ? null : round.getConfigSnapshot();
    }

    private Date windowEnd(GsTask task, GsRound round) {
        return GsAppealRules.windowEnd(task.getReleasedTime(),
            GsAppealRules.windowDaysOf(round == null ? null : round.getConfigSnapshot()));
    }

    private GsAppealVo toVo(GsAppeal a, GsRound round, NameCache names) {
        GsAppealVo vo = new GsAppealVo();
        vo.setAppealId(a.getAppealId());
        vo.setTaskId(a.getTaskId());
        vo.setRoundId(a.getRoundId());
        vo.setRoundName(round == null ? null : round.getRoundName());
        vo.setStoreId(a.getStoreId());
        vo.setStoreCode(a.getStoreCode());
        vo.setStoreName(a.getStoreName());
        vo.setReportVersionNo(a.getReportVersionNo());
        vo.setContent(a.getContent());
        vo.setStatus(a.getStatus());
        vo.setSubmitter(a.getSubmitter());
        vo.setSubmitterName(names.of(a.getSubmitter()));
        vo.setSubmitTime(a.getSubmitTime());
        vo.setDecisionNote(a.getDecisionNote());
        vo.setDecidedTime(a.getDecidedTime());
        vo.setNewVersionNo(a.getNewVersionNo());
        vo.setCloseReason(a.getCloseReason());
        vo.setClosedTime(a.getClosedTime());
        if (names.staff) {
            // 营运核查备注是内部记录，只对员工返回
            vo.setOpsNote(a.getOpsNote());
            vo.setOpsTime(a.getOpsTime());
            vo.setOpsBy(a.getOpsBy());
            vo.setOpsByName(names.of(a.getOpsBy()));
            vo.setDecidedBy(a.getDecidedBy());
            vo.setDecidedByName(names.of(a.getDecidedBy()));
            vo.setClosedBy(a.getClosedBy());
            vo.setClosedByName(names.of(a.getClosedBy()));
        }
        return vo;
    }

    private static void copy(GsAppealVo from, GsAppealDetailVo to) {
        org.springframework.beans.BeanUtils.copyProperties(from, to);
    }

    private static BigDecimal decimal(Object v) {
        return v instanceof Number n ? new BigDecimal(n.toString()).setScale(2, RoundingMode.HALF_UP) : null;
    }

    /** 用户显示名缓存（员工属于默认租户，忽略租户取显示名） */
    private final class NameCache {
        private final boolean staff;
        private final Map<Long, String> map = new HashMap<>();

        private NameCache(boolean staff) {
            this.staff = staff;
        }

        String of(Long userId) {
            if (userId == null) {
                return null;
            }
            return map.computeIfAbsent(userId, id -> {
                try {
                    String name = TenantHelper.ignore(() -> userService.selectNicknameById(id));
                    return name == null ? String.valueOf(id) : name;
                } catch (Exception e) {
                    return String.valueOf(id);
                }
            });
        }
    }
}
