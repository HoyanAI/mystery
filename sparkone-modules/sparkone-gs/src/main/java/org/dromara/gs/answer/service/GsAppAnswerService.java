package org.dromara.gs.answer.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.domain.bo.GsAnswerItemBo;
import org.dromara.gs.answer.domain.bo.GsAnswerSaveBo;
import org.dromara.gs.answer.domain.vo.GsAnswerSaveResultVo;
import org.dromara.gs.answer.domain.vo.GsAppQuestionnaireVo;
import org.dromara.gs.answer.domain.vo.GsAppSheetVo;
import org.dromara.gs.answer.domain.vo.GsAppSubmitVo;
import org.dromara.gs.answer.domain.vo.GsAppTaskVo;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.attachment.GsAttachmentRules;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.service.GsAttachmentService;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.questionnaire.engine.AnswerValueValidator;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.SubmitChecker;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.review.GsAuditFlow;
import org.dromara.gs.review.ai.GsAiDispatchService;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.mapper.SysTenantMapper;
import org.springframework.stereotype.Service;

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
 * 访问员端：任务、问卷下发、答卷读写与提交。
 * 读：先 {@link VisitorScope} 带本人条件查任务，再在任务所属租户里读；写：见 {@link GsAppTaskAccess#write}。
 *
 * @author jin
 */
@Service
public class GsAppAnswerService {

    private static final int MAX_ROWS = 200;
    /** 已提交（评分中、待 QC、已放行合并展示） */
    private static final Set<String> SUBMITTED = Set.of(GsTaskStatus.SCORING, GsTaskStatus.QC, GsTaskStatus.RELEASED);
    private static final long FUTURE_SKEW_MS = 5L * 60 * 1000;

    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final SysTenantMapper tenantMapper;
    private final GsAnswerSheetMapper sheetMapper;
    private final GsAnswerItemMapper itemMapper;
    private final GsAttachmentMapper attachmentMapper;
    private final GsAttachmentService attachmentService;
    private final GsAppTaskAccess access;
    private final GsTaskTransitionService transitionService;
    private final GsAuditLogService auditLogService;
    private final GsAiDispatchService aiDispatchService;
    private final GsAnswerSubmissions submissions;

    public GsAppAnswerService(GsTaskMapper taskMapper, GsRoundMapper roundMapper, SysTenantMapper tenantMapper,
                              GsAnswerSheetMapper sheetMapper, GsAnswerItemMapper itemMapper,
                              GsAttachmentMapper attachmentMapper, GsAttachmentService attachmentService,
                              GsAppTaskAccess access, GsTaskTransitionService transitionService,
                              GsAuditLogService auditLogService, GsAiDispatchService aiDispatchService,
                              GsAnswerSubmissions submissions) {
        this.taskMapper = taskMapper;
        this.roundMapper = roundMapper;
        this.tenantMapper = tenantMapper;
        this.sheetMapper = sheetMapper;
        this.itemMapper = itemMapper;
        this.attachmentMapper = attachmentMapper;
        this.attachmentService = attachmentService;
        this.access = access;
        this.transitionService = transitionService;
        this.auditLogService = auditLogService;
        this.aiDispatchService = aiDispatchService;
        this.submissions = submissions;
    }

    // ---------------------------------------------------------------- 任务

    /**
     * 本人承接的任务（跨租户）。不传状态时列出 ready、doing、returned 和已提交的；待准入、已取消的不列出
     *
     * @param visitorStatus ready、doing、returned、submitted，可空
     */
    public List<GsAppTaskVo> listTasks(String visitorStatus) {
        Set<String> statuses = new LinkedHashSet<>();
        if (StrUtil.isBlank(visitorStatus)) {
            statuses.addAll(List.of(GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.RETURNED));
            statuses.addAll(SUBMITTED);
        } else if ("submitted".equals(visitorStatus)) {
            statuses.addAll(SUBMITTED);
        } else if (Set.of(GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.RETURNED).contains(visitorStatus)) {
            statuses.add(visitorStatus);
        } else {
            throw new ServiceException("状态取值不正确");
        }
        List<GsTask> tasks = VisitorScope.listOwned(taskMapper, new LambdaQueryWrapper<GsTask>()
            .in(GsTask::getStatus, statuses).orderByDesc(GsTask::getTaskId).last("limit " + MAX_ROWS),
            GsTask::getVisitorId);
        return toTaskVos(tasks);
    }

    /** 任务详情与门店信息 */
    public GsAppTaskVo taskDetail(Long taskId) {
        return toTaskVos(List.of(access.requireOwnedTask(taskId))).get(0);
    }

    private List<GsAppTaskVo> toTaskVos(List<GsTask> tasks) {
        if (tasks.isEmpty()) {
            return new ArrayList<>();
        }
        List<GsTask> detailed = tasks.stream().filter(t -> !GsTaskStatus.RELEASED.equals(t.getStatus())).toList();
        Set<Long> taskIds = detailed.stream().map(GsTask::getTaskId).collect(Collectors.toSet());
        Set<Long> roundIds = tasks.stream().map(GsTask::getRoundId).collect(Collectors.toSet());
        Set<String> tenantIds = detailed.stream().map(GsTask::getTenantId).collect(Collectors.toSet());
        // 轮次、答卷只按“本人任务里引用到的编号”批量查；答卷另带本人条件
        Map<Long, GsRound> rounds = VisitorScope.crossTenant(() -> roundMapper.selectList(
                new LambdaQueryWrapper<GsRound>().in(GsRound::getRoundId, roundIds)))
            .stream().collect(Collectors.toMap(GsRound::getRoundId, Function.identity()));
        Map<Long, GsAnswerSheet> sheets = taskIds.isEmpty() ? Map.of() : VisitorScope.listOwned(sheetMapper,
                new LambdaQueryWrapper<GsAnswerSheet>().in(GsAnswerSheet::getTaskId, taskIds), GsAnswerSheet::getVisitorId)
            .stream().collect(Collectors.toMap(GsAnswerSheet::getTaskId, Function.identity(), (a, b) -> a));
        Map<String, String> tenantNames = tenantIds.isEmpty() ? Map.of() : tenantMapper.selectList(new LambdaQueryWrapper<SysTenant>()
                .select(SysTenant::getTenantId, SysTenant::getCompanyName).in(SysTenant::getTenantId, tenantIds))
            .stream().collect(Collectors.toMap(SysTenant::getTenantId,
                t -> t.getCompanyName() == null ? "" : t.getCompanyName(), (a, b) -> a));
        List<GsAppTaskVo> rows = new ArrayList<>(tasks.size());
        for (GsTask t : tasks) {
            GsRound round = rounds.get(t.getRoundId());
            GsAppTaskVo vo = new GsAppTaskVo();
            vo.setTaskId(t.getTaskId());
            vo.setStoreName(t.getStoreName());
            vo.setFinalPrice(t.getFinalPrice());
            vo.setStatus(t.getStatus());
            vo.setVisitorStatus(visitorStatus(t.getStatus()));
            if (round != null) {
                vo.setStartDate(round.getStartDate());
                vo.setEndDate(round.getEndDate());
            }
            rows.add(vo);
            if (GsTaskStatus.RELEASED.equals(t.getStatus())) {
                continue;
            }
            vo.setTenantName(tenantNames.get(t.getTenantId()));
            vo.setStoreCode(t.getStoreCode());
            vo.setCity(t.getCity());
            vo.setAddress(t.getAddress());
            vo.setRoundName(round == null ? null : round.getRoundName());
            GsAnswerSheet sheet = sheets.get(t.getTaskId());
            vo.setSubmitCount(sheet == null || sheet.getSubmitCount() == null ? 0 : sheet.getSubmitCount());
            if (sheet != null && GsTaskStatus.RETURNED.equals(t.getStatus())) {
                vo.setReturnReason(sheet.getReturnReason());
            }
        }
        return rows;
    }

    static String visitorStatus(String taskStatus) {
        return SUBMITTED.contains(taskStatus) ? "submitted" : taskStatus;
    }

    // ---------------------------------------------------------------- 问卷

    /**
     * 下发问卷：任务为 ready、doing、returned（可填写）或 scoring、qc（只读，readonly 为 true）
     * 且承接人是本人才下发；待准入、已取消、已撤回的不下发。
     * 已去掉对访问员隐藏的题；不含分值、权重、评分来源、选项分值、hiddenFromClient。
     * 跳转目标若是被删掉的隐藏题，已由 VisitorRenderFilter 改指向其后第一道可见的题，后面没有可见题时为 $end
     */
    public GsAppQuestionnaireVo questionnaire(Long taskId) {
        GsTask owned = access.requireOwnedTask(taskId);
        GsAppTaskAccess.requireContentReadable(owned);
        boolean writable = GsAppTaskAccess.WRITABLE.contains(owned.getStatus());
        GsAppTaskAccess.Visible v = access.read(owned, () -> access.visibleSchema(owned.getVersionId()));
        GsAppQuestionnaireVo vo = buildQuestionnaire(v);
        vo.setReadonly(!writable);
        return vo;
    }

    static GsAppQuestionnaireVo buildQuestionnaire(GsAppTaskAccess.Visible v) {
        GsAppQuestionnaireVo vo = new GsAppQuestionnaireVo();
        vo.setVersionId(v.versionId());
        vo.setRenderSchema(v.renderSchema());
        List<GsAppQuestionnaireVo.ModuleRow> modules = new ArrayList<>();
        List<GsAppQuestionnaireVo.QuestionRow> questions = new ArrayList<>();
        for (QuestionnaireSchema.Module m : v.schema().modules()) {
            GsAppQuestionnaireVo.ModuleRow mr = new GsAppQuestionnaireVo.ModuleRow();
            mr.setModuleKey(m.key);
            mr.setTitle(m.title);
            mr.setQuestionKeys(m.questions.stream().map(q -> q.key).toList());
            modules.add(mr);
            for (QuestionnaireSchema.Question q : m.questions) {
                GsAppQuestionnaireVo.QuestionRow qr = new GsAppQuestionnaireVo.QuestionRow();
                qr.setQuestionKey(q.key);
                qr.setModuleKey(m.key);
                qr.setTitle(q.title);
                qr.setKind(q.kind);
                qr.setRequired(q.required);
                qr.setJumps(new LinkedHashMap<>(q.jumps));
                qr.setOptions(q.options.stream().map(o -> {
                    GsAppQuestionnaireVo.OptionRow or = new GsAppQuestionnaireVo.OptionRow();
                    or.setLabel(o.label());
                    or.setValue(o.value());
                    return or;
                }).toList());
                if ("rating".equals(q.kind)) {
                    qr.setMaxRating(q.maxRating);
                }
                qr.setTranscribe(q.transcribe && ("text".equals(q.kind) || "textarea".equals(q.kind)));
                if (AnswerValueValidator.isAttachmentKind(q.kind)) {
                    GsAppQuestionnaireVo.AttachmentRule rule = new GsAppQuestionnaireVo.AttachmentRule();
                    rule.setKind(q.kind);
                    rule.setAccept(GsAttachmentRules.acceptList(q.kind,
                        q.extra.get("attachmentFormats") instanceof List<?> l ? l : null));
                    rule.setMaxCount(GsAttachmentRules.maxCount(q.extra.get("max")));
                    qr.setAttachment(rule);
                }
                questions.add(qr);
            }
        }
        vo.setModules(modules);
        vo.setQuestions(questions);
        return vo;
    }

    // ---------------------------------------------------------------- 答卷

    /** 本人这份答卷；没有就返回空答卷，不建库记录 */
    public GsAppSheetVo sheet(Long taskId) {
        GsTask owned = access.requireOwnedTask(taskId);
        GsAppTaskAccess.requireContentReadable(owned);
        return access.read(owned, () -> {
            GsAppSheetVo vo = new GsAppSheetVo();
            GsAnswerSheet sheet = access.findSheet(taskId, owned.getVisitorId());
            if (sheet == null) {
                return vo;
            }
            vo.setSheetId(sheet.getSheetId());
            vo.setStatus(sheet.getStatus());
            vo.setSubmitCount(sheet.getSubmitCount());
            vo.setReturnReason(sheet.getReturnReason());
            vo.setCurrentModule(sheet.getCurrentModule());
            for (GsAnswerItem item : visitorItems(sheet.getSheetId())) {
                GsAppSheetVo.Answer a = new GsAppSheetVo.Answer();
                a.setValue(QuestionnaireJson.MAPPER.readValue(item.getValue(), Object.class));
                a.setClientTime(item.getClientTime());
                vo.getAnswers().put(item.getQuestionKey(), a);
            }
            List<GsAttachment> files = attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
                .eq(GsAttachment::getSheetId, sheet.getSheetId()).eq(GsAttachment::getVisitorId, owned.getVisitorId())
                .in(GsAttachment::getStatus, GsAttachmentStatus.UPLOADING, GsAttachmentStatus.MERGING,
                    GsAttachmentStatus.SAVED)
                .orderByAsc(GsAttachment::getAttachmentId));
            for (GsAttachment f : files) {
                if (GsAttachmentStatus.SAVED.equals(f.getStatus())) {
                    vo.getAttachments().computeIfAbsent(f.getQuestionKey(), k -> new ArrayList<>())
                        .add(attachmentService.toVo(f));
                } else {
                    vo.getUploading().computeIfAbsent(f.getQuestionKey(), k -> new ArrayList<>())
                        .add(attachmentService.toUploadingVo(f));
                }
            }
            return vo;
        });
    }

    private List<GsAnswerItem> visitorItems(Long sheetId) {
        return itemMapper.selectList(new LambdaQueryWrapper<GsAnswerItem>()
            .eq(GsAnswerItem::getSheetId, sheetId).eq(GsAnswerItem::getLayer, GsAnswerLayer.VISITOR));
    }

    /**
     * 批量即时保存作答（离线补传也用），逐项给出结果：合法的保存；clientTime 旧于已存的跳过并带回服务端当前值；
     * 不合法的（题目不存在或不可见、附件题、值形状错、含不支持字符）拒绝并给原因，不影响其他项。
     * 任务不可写、答卷已提交等整体性问题仍抛业务异常。第一次有合法项时建答卷并把任务 ready 转为 doing
     */
    public GsAnswerSaveResultVo saveAnswers(Long taskId, GsAnswerSaveBo bo) {
        return access.write(taskId, ctx -> {
            GsAppTaskAccess.checkVersion(ctx.task(), bo.getVersionId());
            GsAnswerSaveResultVo result = new GsAnswerSaveResultVo();
            GsAnswerSheet current = access.findSheet(ctx.task().getTaskId(), ctx.visitorId());
            GsAppTaskAccess.requireWritableSheet(current);
            GsAppTaskAccess.Visible v = access.visibleSchema(ctx.task().getVersionId());
            Map<String, QuestionnaireSchema.Question> byKey = new HashMap<>();
            v.schema().questions().forEach(q -> byKey.put(q.key, q));
            long now = System.currentTimeMillis();
            // 先校验出合法项（同一题重复出现时按顺序处理）
            List<GsAnswerItemBo> valid = new ArrayList<>();
            List<Object> normalizedValues = new ArrayList<>();
            for (GsAnswerItemBo item : bo.getItems()) {
                QuestionnaireSchema.Question q = byKey.get(item.getQuestionKey());
                if (q == null) {
                    reject(result, item.getQuestionKey(), "题目不存在或不可作答");
                    continue;
                }
                try {
                    normalizedValues.add(AnswerValueValidator.normalize(q, item.getValue()));
                    valid.add(item);
                } catch (ServiceException e) {
                    reject(result, item.getQuestionKey(), e.getMessage());
                }
            }
            String currentModule = bo.getCurrentModule();
            boolean moduleOk = StrUtil.isNotBlank(currentModule)
                && v.schema().modules().stream().anyMatch(m -> m.key.equals(currentModule));
            // 只浏览模块没有实际作答时，不新建空答卷占用本轮的旧版本。
            if (valid.isEmpty() && (!moduleOk || current == null)) {
                return result;
            }
            GsAnswerSheet sheet = access.ensureSheet(ctx);
            Set<String> keys = valid.stream().map(GsAnswerItemBo::getQuestionKey).collect(Collectors.toSet());
            Map<String, GsAnswerItem> existing = keys.isEmpty() ? Map.of()
                : itemMapper.selectList(new LambdaQueryWrapper<GsAnswerItem>()
                    .eq(GsAnswerItem::getSheetId, sheet.getSheetId())
                    .eq(GsAnswerItem::getLayer, GsAnswerLayer.VISITOR)
                    .in(GsAnswerItem::getQuestionKey, keys))
                .stream().collect(Collectors.toMap(GsAnswerItem::getQuestionKey, Function.identity()));
            // 按请求顺序决出每题的最终写入：clientTime 不早于当前（已存或本次前面的项）才生效
            Map<String, String> pendingJson = new LinkedHashMap<>();
            Map<String, Long> pendingTime = new HashMap<>();
            Set<String> saved = new LinkedHashSet<>();
            for (int i = 0; i < valid.size(); i++) {
                GsAnswerItemBo item = valid.get(i);
                String key = item.getQuestionKey();
                long time = item.getClientTime() == null || item.getClientTime() > now + FUTURE_SKEW_MS
                    ? now : item.getClientTime();
                Long curTime = pendingTime.containsKey(key) ? pendingTime.get(key)
                    : existing.containsKey(key) ? existing.get(key).getClientTime() : null;
                if (curTime != null && time < curTime) {
                    String curJson = pendingJson.containsKey(key) ? pendingJson.get(key) : existing.get(key).getValue();
                    GsAnswerSaveResultVo.Skipped sk = new GsAnswerSaveResultVo.Skipped();
                    sk.setQuestionKey(key);
                    sk.setServerValue(QuestionnaireJson.MAPPER.readValue(curJson, Object.class));
                    sk.setServerClientTime(curTime);
                    result.getSkipped().add(sk);
                    continue;
                }
                pendingJson.put(key, QuestionnaireJson.write(normalizedValues.get(i)));
                pendingTime.put(key, time);
                saved.add(key);
            }
            for (Map.Entry<String, String> e : pendingJson.entrySet()) {
                GsAnswerItem old = existing.get(e.getKey());
                long time = pendingTime.get(e.getKey());
                if (old == null) {
                    GsAnswerItem n = new GsAnswerItem();
                    n.setTenantId(ctx.task().getTenantId());
                    n.setSheetId(sheet.getSheetId());
                    n.setTaskId(ctx.task().getTaskId());
                    n.setQuestionKey(e.getKey());
                    n.setLayer(GsAnswerLayer.VISITOR);
                    n.setValue(e.getValue());
                    n.setClientTime(time);
                    n.setOperator(ctx.visitorId());
                    itemMapper.insert(n);
                } else {
                    itemMapper.update(null, new LambdaUpdateWrapper<GsAnswerItem>()
                        .eq(GsAnswerItem::getItemId, old.getItemId())
                        .set(GsAnswerItem::getValue, e.getValue())
                        .set(GsAnswerItem::getClientTime, time)
                        .set(GsAnswerItem::getOperator, ctx.visitorId())
                        .set(GsAnswerItem::getUpdateTime, new Date()));
                }
            }
            if (moduleOk) {
                sheetMapper.update(null, new LambdaUpdateWrapper<GsAnswerSheet>()
                    .eq(GsAnswerSheet::getSheetId, sheet.getSheetId())
                    .set(GsAnswerSheet::getCurrentModule, currentModule));
            }
            result.getSaved().addAll(saved);
            return result;
        });
    }

    private static void reject(GsAnswerSaveResultVo result, String key, String message) {
        GsAnswerSaveResultVo.Rejected r = new GsAnswerSaveResultVo.Rejected();
        r.setQuestionKey(key);
        r.setMessage(message);
        result.getRejected().add(r);
    }

    /**
     * 提交：用访问员作答在服务端重新计算跳转，再查必填。缺项时不提交，返回 missing。
     * 通过后答卷转 submitted、submit_count 加 1，任务 doing 或 returned 转 scoring，并写审计。
     * 轮次收尾中只接受补正重提（已提交过），已完结的轮次不接受提交
     */
    public GsAppSubmitVo submit(Long taskId, Long versionId) {
        return access.write(taskId, ctx -> {
            GsAppTaskAccess.checkVersion(ctx.task(), versionId);
            GsTask task = ctx.task();
            GsRound round = roundMapper.selectById(task.getRoundId());
            GsAnswerSheet existing = access.findSheet(task.getTaskId(), ctx.visitorId());
            GsAppTaskAccess.requireWritableSheet(existing);
            if (round != null && GsRoundStatus.FINISHED.equals(round.getStatus())) {
                throw new ServiceException("本轮已完结，不能提交");
            }
            if (round != null && GsRoundStatus.CLOSING.equals(round.getStatus())
                && (existing == null || existing.getSubmitCount() == null || existing.getSubmitCount() <= 0)) {
                throw new ServiceException("本轮已进入收尾，只接受补正后重新提交");
            }
            GsAppTaskAccess.Visible v = access.visibleSchema(task.getVersionId());
            Map<String, Object> answers = new HashMap<>();
            Map<String, Integer> saved = new HashMap<>();
            List<GsAttachment> savedAttachments = List.of();
            if (existing != null) {
                for (GsAnswerItem item : visitorItems(existing.getSheetId())) {
                    answers.put(item.getQuestionKey(), QuestionnaireJson.MAPPER.readValue(item.getValue(), Object.class));
                }
                savedAttachments = attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
                        .eq(GsAttachment::getSheetId, existing.getSheetId())
                        .eq(GsAttachment::getVisitorId, ctx.visitorId())
                        .eq(GsAttachment::getStatus, GsAttachmentStatus.SAVED)
                        .orderByAsc(GsAttachment::getAttachmentId));
                savedAttachments.forEach(a -> saved.merge(a.getQuestionKey(), 1, Integer::sum));
            }
            List<SubmitChecker.Missing> missing = SubmitChecker.check(v.full(), answers, saved);
            GsAppSubmitVo vo = new GsAppSubmitVo();
            if (!missing.isEmpty()) {
                vo.setMissing(missing);
                vo.setStatus(existing == null ? GsSheetStatus.DRAFT : existing.getStatus());
                vo.setSubmitCount(existing == null ? 0 : existing.getSubmitCount());
                return vo;
            }
            GsAnswerSheet sheet = access.ensureSheet(ctx);
            Date now = new Date();
            int before = sheet.getSubmitCount() == null ? 0 : sheet.getSubmitCount();
            int rows = sheetMapper.update(null, new LambdaUpdateWrapper<GsAnswerSheet>()
                .eq(GsAnswerSheet::getSheetId, sheet.getSheetId())
                .in(GsAnswerSheet::getStatus, GsSheetStatus.DRAFT, GsSheetStatus.RETURNED)
                .set(GsAnswerSheet::getStatus, GsSheetStatus.SUBMITTED)
                .set(GsAnswerSheet::getSubmitCount, before + 1)
                .set(GsAnswerSheet::getFirstSubmitTime, sheet.getFirstSubmitTime() == null ? now : sheet.getFirstSubmitTime())
                .set(GsAnswerSheet::getLastSubmitTime, now)
                .set(GsAnswerSheet::getReturnReason, null));
            if (rows == 0) {
                throw new ServiceException("答卷已提交，不能重复提交");
            }
            submissions.save(sheet, before + 1, now, answers, savedAttachments);
            transitionService.advance(task, GsTaskStatus.SCORING, "submit");
            // B10：进入审核。补正重提也一样回到第一步（CK 层保留，AI 层清掉重新分发）
            List<GsAuditStep> steps = GsAuditFlow.parseSteps(round == null ? null : round.getConfigSnapshot());
            String firstStep = GsAuditFlow.firstStep(steps);
            String firstStatus = GsAuditFlow.taskStatus(steps, firstStep);
            Boolean sampled = GsTaskStatus.QC.equals(firstStatus) ? Boolean.valueOf(GsAuditFlow.sampled(task.getTaskId(),
                GsAuditFlow.sampleRate(round == null ? null : round.getConfigSnapshot()))) : Boolean.FALSE;
            transitionService.moveReview(task, firstStatus, firstStep, sampled, null, "enter_review", null);
            aiDispatchService.dispatch(task, sheet);
            auditLogService.record(GsAuditLogService.BIZ_SHEET, sheet.getSheetId(), "submit",
                Map.of("status", sheet.getStatus(), "submitCount", before),
                Map.of("status", GsSheetStatus.SUBMITTED, "submitCount", before + 1), null);
            vo.setStatus(GsSheetStatus.SUBMITTED);
            vo.setSubmitCount(before + 1);
            return vo;
        });
    }
}
