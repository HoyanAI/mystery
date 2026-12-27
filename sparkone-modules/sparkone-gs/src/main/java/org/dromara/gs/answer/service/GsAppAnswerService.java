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
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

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
    /** 已提交（评分中、待重评、待 QC、已放行合并展示） */
    private static final Set<String> SUBMITTED = Set.of(GsTaskStatus.SCORING, GsTaskStatus.RESCORING, GsTaskStatus.QC, GsTaskStatus.RELEASED);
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
            vo.setRoundId(t.getRoundId());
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

    /** 当前题和进度由服务端确定，禁止从渲染结构或跳转配置预览后续题目。 */
    public GsAppQuestionnaireVo questionnaire(Long taskId) {
        GsTask owned = access.requireOwnedTask(taskId);
        GsAppTaskAccess.requireContentReadable(owned);
        return access.read(owned, () -> {
            GsAnswerSheet sheet = access.findSheet(taskId, owned.getVisitorId());
            GsAppTaskAccess.requireWritableSheet(sheet);
            var visible = access.visibleSchema(owned.getVersionId());
            if (sheet != null && GsSheetStatus.RETURNED.equals(sheet.getStatus())) {
                return buildQuestionnaire(visible, sheet, visitorAnswers(sheet.getSheetId()));
            }
            return buildQuestionnaire(visible, sheet);
        });
    }

    static GsAppQuestionnaireVo buildQuestionnaire(GsAppTaskAccess.Visible v, GsAnswerSheet sheet) {
        return buildQuestionnaire(v, sheet, Map.of());
    }

    static GsAppQuestionnaireVo buildQuestionnaire(GsAppTaskAccess.Visible v, GsAnswerSheet sheet,
                                                  Map<String, Object> returnAnswers) {
        GsAppQuestionnaireVo vo = new GsAppQuestionnaireVo();
        List<String> pending = AnswerProgress.pending(v.schema(), sheet);
        String key = pending.isEmpty() ? null : pending.getFirst();
        int remaining = pending.size();
        if (!returnAnswers.isEmpty() && !pending.isEmpty()) {
            // 补正队列还保留了改选后可能出现的分支，进度只统计当前可达的题。
            Set<String> visible = AnswerProgress.visibleKeys(v.full(), returnAnswers);
            remaining = (int) pending.stream().filter(visible::contains).count();
        }
        vo.setVersionId(v.versionId());
        vo.setReadonly(false);
        vo.setFinished(key == null);
        vo.setCompletedCount(completedCount(sheet));
        vo.setTotalCount(vo.getCompletedCount() + remaining);
        ArrayNode render = QuestionnaireJson.MAPPER.createArrayNode();
        for (var module : v.renderSchema()) {
            for (var child : module.path("children")) {
                if (key != null && key.equals(child.path("field").asString(""))) {
                    ObjectNode only = (ObjectNode) module.deepCopy();
                    ObjectNode question = (ObjectNode) child.deepCopy();
                    if (question.get("gs") instanceof ObjectNode gs) {
                        gs.remove("jumps");
                    }
                    only.putArray("children").add(question);
                    render.add(only);
                }
            }
        }
        vo.setRenderSchema(render);
        List<GsAppQuestionnaireVo.ModuleRow> modules = new ArrayList<>();
        List<GsAppQuestionnaireVo.QuestionRow> questions = new ArrayList<>();
        for (QuestionnaireSchema.Module m : v.schema().modules()) {
            if (m.questions.stream().noneMatch(q -> q.key.equals(key))) {
                continue;
            }
            GsAppQuestionnaireVo.ModuleRow mr = new GsAppQuestionnaireVo.ModuleRow();
            mr.setModuleKey(m.key);
            mr.setTitle(m.title);
            mr.setQuestionKeys(List.of(key));
            modules.add(mr);
            for (QuestionnaireSchema.Question q : m.questions) {
                if (!q.key.equals(key)) {
                    continue;
                }
                GsAppQuestionnaireVo.QuestionRow qr = new GsAppQuestionnaireVo.QuestionRow();
                qr.setQuestionKey(q.key);
                qr.setModuleKey(m.key);
                qr.setTitle(q.title);
                qr.setKind(q.kind);
                qr.setRequired(q.required);
                qr.setJumps(Map.of());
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
            GsAppTaskAccess.requireWritableSheet(sheet);
            var schema = access.visibleSchema(owned.getVersionId()).schema();
            String key = AnswerProgress.current(schema, sheet);
            if (key == null) {
                return vo;
            }
            vo.setCurrentModule(schema.questions().get(schema.indexOf(key)).moduleKey);
            for (GsAnswerItem item : visitorItems(sheet.getSheetId())) {
                if (!key.equals(item.getQuestionKey())) {
                    continue;
                }
                GsAppSheetVo.Answer a = new GsAppSheetVo.Answer();
                a.setValue(QuestionnaireJson.MAPPER.readValue(item.getValue(), Object.class));
                a.setClientTime(item.getClientTime());
                vo.getAnswers().put(item.getQuestionKey(), a);
            }
            List<GsAttachment> files = attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
                .eq(GsAttachment::getSheetId, sheet.getSheetId()).eq(GsAttachment::getVisitorId, owned.getVisitorId())
                .eq(GsAttachment::getQuestionKey, key)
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

    private Map<String, Object> visitorAnswers(Long sheetId) {
        Map<String, Object> answers = new HashMap<>();
        for (GsAnswerItem item : visitorItems(sheetId)) {
            answers.put(item.getQuestionKey(), QuestionnaireJson.MAPPER.readValue(item.getValue(), Object.class));
        }
        return answers;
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
            String keyNow = AnswerProgress.current(v.schema(), current);
            long now = System.currentTimeMillis();
            // 先校验出合法项（同一题重复出现时按顺序处理）
            List<GsAnswerItemBo> valid = new ArrayList<>();
            List<Object> normalizedValues = new ArrayList<>();
            for (GsAnswerItemBo item : bo.getItems()) {
                if (keyNow == null || !keyNow.equals(item.getQuestionKey())) {
                    reject(result, item.getQuestionKey(), "只能修改当前题，请重新打开任务继续填写");
                    continue;
                }
                QuestionnaireSchema.Question q = v.schema().questions().get(v.schema().indexOf(keyNow));
                try {
                    normalizedValues.add(AnswerValueValidator.normalize(q, item.getValue()));
                    valid.add(item);
                } catch (ServiceException e) {
                    reject(result, item.getQuestionKey(), e.getMessage());
                }
            }
            if (valid.isEmpty()) {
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

    private static int completedCount(GsAnswerSheet sheet) {
        return sheet == null || sheet.getCompletedCount() == null ? 0 : sheet.getCompletedCount();
    }

    /** 在任务锁内校验已落库的本题答案并前进。重复点击和旧页请求不能越过下一题。 */
    public void advance(Long taskId, Long versionId, String questionKey) {
        access.write(taskId, ctx -> {
            GsAppTaskAccess.checkVersion(ctx.task(), versionId);
            var schema = access.visibleSchema(ctx.task().getVersionId()).full();
            GsAnswerSheet sheet = access.ensureSheet(ctx);
            var current = AnswerProgress.requireCurrent(schema, sheet, questionKey);
            Map<String, Object> answers = visitorAnswers(sheet.getSheetId());
            if (AnswerValueValidator.isAttachmentKind(current.kind)) {
                var files = attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
                    .eq(GsAttachment::getSheetId, sheet.getSheetId())
                    .eq(GsAttachment::getVisitorId, ctx.visitorId())
                    .eq(GsAttachment::getQuestionKey, questionKey)
                    .in(GsAttachment::getStatus, GsAttachmentStatus.SAVED, GsAttachmentStatus.UPLOADING,
                        GsAttachmentStatus.MERGING));
                if (files.stream().anyMatch(f -> !GsAttachmentStatus.SAVED.equals(f.getStatus()))) {
                    throw new ServiceException("请完成或取消本题正在上传的附件");
                }
                if (current.required && files.isEmpty()) {
                    throw new ServiceException("请先上传本题附件");
                }
            } else if (SubmitChecker.missingAnswer(current, answers.get(questionKey))) {
                throw new ServiceException("请先回答本题");
            }
            var step = AnswerProgress.advance(schema, sheet, answers);
            if (!step.skipped().isEmpty()) {
                // 历次正式提交有独立快照。移除当前层中已退出路径的旧值，避免再次改分支时带回。
                itemMapper.delete(new LambdaQueryWrapper<GsAnswerItem>()
                    .eq(GsAnswerItem::getSheetId, sheet.getSheetId())
                    .in(GsAnswerItem::getQuestionKey, step.skipped())
                    .in(GsAnswerItem::getLayer, GsAnswerLayer.VISITOR, GsAnswerLayer.CK));
                attachmentService.archiveSkipped(sheet, step.skipped());
            }
            if (GsSheetStatus.RETURNED.equals(sheet.getStatus())) {
                // 新开放的题也不能沿用曾在内部判定路径中填写的旧判定。
                itemMapper.delete(new LambdaQueryWrapper<GsAnswerItem>()
                    .eq(GsAnswerItem::getSheetId, sheet.getSheetId())
                    .eq(GsAnswerItem::getQuestionKey, questionKey)
                    .eq(GsAnswerItem::getLayer, GsAnswerLayer.CK));
            }
            String module = step.pending().isEmpty() ? null
                : schema.questions().get(schema.indexOf(step.pending().getFirst())).moduleKey;
            sheetMapper.update(null, new LambdaUpdateWrapper<GsAnswerSheet>()
                .eq(GsAnswerSheet::getSheetId, sheet.getSheetId())
                .set(GsAnswerSheet::getPendingQuestions, QuestionnaireJson.write(step.pending()))
                .set(GsAnswerSheet::getCompletedCount, completedCount(sheet) + 1)
                .set(GsAnswerSheet::getCurrentModule, module));
            return null;
        });
    }

    /**
     * 提交：用访问员作答在服务端重新计算跳转，再查必填。缺项时不提交，返回 missing。
     * 通过后答卷转 submitted、submit_count 加 1，按退回来源进入评分或重评，并写审计。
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
            if (AnswerProgress.current(v.schema(), existing) != null) {
                throw new ServiceException("请先逐题确认后再提交");
            }
            Map<String, Object> answers = existing == null ? new HashMap<>() : visitorAnswers(existing.getSheetId());
            Map<String, Integer> saved = new HashMap<>();
            List<GsAttachment> savedAttachments = List.of();
            if (existing != null) {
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
            Set<String> visible = AnswerProgress.visibleKeys(v.full(), answers);
            answers.keySet().retainAll(visible);
            submissions.save(sheet, before + 1, now, answers, savedAttachments.stream()
                .filter(file -> visible.contains(file.getQuestionKey())).toList());
            // 补正重提回到审核第一步，保留未受影响的 CK 判定，AI 层重新分发。
            List<GsAuditStep> steps = GsAuditFlow.parseSteps(round == null ? null : round.getConfigSnapshot());
            String firstStep = GsAuditFlow.firstStep(steps);
            String firstStatus = GsAuditFlow.taskStatus(steps, firstStep);
            if (GsTaskStatus.RETURNED.equals(task.getStatus()) && GsTaskStatus.SCORING.equals(firstStatus)
                && GsTaskStatus.isCkReview(auditLogService.lastVisitorReturnStatus(taskId))) {
                firstStatus = GsTaskStatus.RESCORING;
            }
            transitionService.advance(task, GsTaskStatus.QC.equals(firstStatus) ? GsTaskStatus.SCORING : firstStatus, "submit");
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
