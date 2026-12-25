package org.dromara.gs.report.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.GsRetentionRules;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.appeal.service.GsAppealService;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.report.GsReportFileRules;
import org.dromara.gs.report.GsReportFileStatus;
import org.dromara.gs.report.GsReportRules;
import org.dromara.gs.report.domain.GsReportFile;
import org.dromara.gs.report.domain.GsReportFileVersion;
import org.dromara.gs.report.domain.bo.GsReportQueryBo;
import org.dromara.gs.report.domain.vo.GsReportDetailVo;
import org.dromara.gs.report.domain.vo.GsReportRoundVo;
import org.dromara.gs.report.domain.vo.GsReportSummaryExportVo;
import org.dromara.gs.report.domain.vo.GsReportSummaryVo;
import org.dromara.gs.report.domain.vo.GsReportTaskExportVo;
import org.dromara.gs.report.domain.vo.GsReportTaskVo;
import org.dromara.gs.report.domain.vo.GsReportUrlVo;
import org.dromara.gs.report.mapper.GsReportFileMapper;
import org.dromara.gs.report.mapper.GsReportFileVersionMapper;
import org.dromara.gs.report.mapper.GsReportStatMapper;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 标准报告：已放行任务列表、单店报告、附件地址、全国汇总与导出数据。
 * 所有查询先经 {@link GsReportAccess#scope()}：员工不限门店（须已切换品牌租户），客户只看授权门店且集合为空时不查库，
 * 访问员直接报错。答案取报告版本快照，题目元数据取问卷版本结构
 *
 * @author jin
 */
@Service
@RequiredArgsConstructor
public class GsReportService {

    public static final String DIM_NATIONAL = "national";
    public static final String DIM_REGION = "region";
    public static final String DIM_SUB_REGION = "subRegion";
    public static final String DIM_STORE = "store";

    private static final Duration URL_TTL = Duration.ofHours(1);
    private static final int EXPORT_BATCH = 500;

    private final GsReportAccess access;
    private final GsReviewData data;
    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsReportVersionMapper reportMapper;
    private final GsReportFileMapper fileMapper;
    private final GsReportFileVersionMapper fileVersionMapper;
    private final GsReportStatMapper statMapper;
    private final GsAttachmentMapper attachmentMapper;
    private final GsObjectStore store;
    private final GsAppealService appealService;

    // ---------------------------------------------------------------- 轮次与任务列表

    /** 有已放行任务的轮次（客户只算授权门店），按轮次编号倒序 */
    public List<GsReportRoundVo> rounds() {
        GsReportAccess.Scope scope = access.scope();
        if (scope.empty()) {
            return List.of();
        }
        List<Map<String, Object>> groups = taskMapper.selectMaps(new QueryWrapper<GsTask>()
            .select("round_id", "count(*) as released_count")
            .eq("status", GsTaskStatus.RELEASED)
            .in(scope.storeIds() != null, "store_id", scope.storeIds())
            .isNotNull("round_id").groupBy("round_id").orderByDesc("round_id"));
        List<Long> ids = groups.stream().map(g -> ((Number) g.get("round_id")).longValue()).toList();
        Map<Long, GsRound> rounds = loadRounds(ids);
        List<GsReportRoundVo> list = new ArrayList<>();
        for (Map<String, Object> g : groups) {
            Long id = ((Number) g.get("round_id")).longValue();
            GsRound r = rounds.get(id);
            if (r == null) {
                continue;
            }
            GsReportRoundVo vo = new GsReportRoundVo();
            vo.setRoundId(id);
            vo.setRoundName(r.getRoundName());
            vo.setStartDate(r.getStartDate());
            vo.setEndDate(r.getEndDate());
            vo.setReleasedCount(((Number) g.get("released_count")).intValue());
            list.add(vo);
        }
        return list;
    }

    /** 已放行任务分页，只有内部员工可见已发布的上传报告数 */
    public TableDataInfo<GsReportTaskVo> tasks(GsReportQueryBo bo, PageQuery pageQuery) {
        GsReportAccess.Scope scope = access.scope();
        if (scope.empty()) {
            return TableDataInfo.build(new ArrayList<GsReportTaskVo>());
        }
        Page<GsTask> page = taskMapper.selectPage(pageQuery.build(),
            releasedTasks(scope, bo).orderByDesc(GsTask::getReleasedTime).orderByAsc(GsTask::getTaskId));
        TableDataInfo<GsReportTaskVo> info = TableDataInfo.build(toRows(page.getRecords(), scope.staff()));
        info.setTotal(page.getTotal());
        return info;
    }

    private LambdaQueryWrapper<GsTask> releasedTasks(GsReportAccess.Scope scope, GsReportQueryBo bo) {
        return new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getStatus, GsTaskStatus.RELEASED)
            .in(scope.storeIds() != null, GsTask::getStoreId, scope.storeIds())
            .eq(bo.getRoundId() != null, GsTask::getRoundId, bo.getRoundId())
            .eq(StrUtil.isNotBlank(bo.getRegion()), GsTask::getRegion, bo.getRegion())
            .eq(StrUtil.isNotBlank(bo.getSubRegion()), GsTask::getSubRegion, bo.getSubRegion())
            .eq(StrUtil.isNotBlank(bo.getCity()), GsTask::getCity, bo.getCity())
            .like(StrUtil.isNotBlank(bo.getStoreCode()), GsTask::getStoreCode, bo.getStoreCode());
    }

    private List<GsReportTaskVo> toRows(List<GsTask> tasks, boolean staff) {
        if (tasks.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> taskIds = tasks.stream().map(GsTask::getTaskId).toList();
        Map<Long, GsRound> rounds = loadRounds(tasks.stream().map(GsTask::getRoundId).filter(x -> x != null).distinct().toList());
        Map<Long, GsReportVersion> latest = latestVersions(taskIds, false);
        Map<Long, Integer> published = staff ? publishedCounts(taskIds) : Map.of();
        List<GsReportTaskVo> rows = new ArrayList<>(tasks.size());
        for (GsTask t : tasks) {
            Integer count = staff ? published.getOrDefault(t.getTaskId(), 0) : null;
            rows.add(toRow(t, rounds.get(t.getRoundId()), latest.get(t.getTaskId()), count));
        }
        return rows;
    }

    private static GsReportTaskVo toRow(GsTask t, GsRound round, GsReportVersion v, Integer publishedCount) {
        GsReportTaskVo vo = new GsReportTaskVo();
        vo.setTaskId(t.getTaskId());
        vo.setRoundId(t.getRoundId());
        vo.setRoundName(round == null ? null : round.getRoundName());
        vo.setStoreId(t.getStoreId());
        vo.setStoreCode(t.getStoreCode());
        vo.setStoreName(t.getStoreName());
        vo.setProvince(t.getProvince());
        vo.setCity(t.getCity());
        vo.setRegion(t.getRegion());
        vo.setSubRegion(t.getSubRegion());
        BigDecimal passLine = GsReportRules.passLineOf(round == null ? null : round.getConfigSnapshot());
        vo.setPassLine(passLine);
        vo.setVersionNo(v == null ? null : v.getVersionNo());
        vo.setTotal(v == null ? null : v.getTotal());
        vo.setPassed(GsReportRules.isPassed(vo.getTotal(), passLine));
        vo.setReleasedTime(t.getReleasedTime());
        vo.setPublishedFileCount(publishedCount);
        return vo;
    }

    private Map<Long, GsRound> loadRounds(List<Long> ids) {
        Map<Long, GsRound> map = new HashMap<>();
        if (!ids.isEmpty()) {
            for (GsRound r : roundMapper.selectList(new LambdaQueryWrapper<GsRound>().in(GsRound::getRoundId, ids))) {
                map.put(r.getRoundId(), r);
            }
        }
        return map;
    }

    /** 每个任务的最新报告版本（只取列表需要的列，模块分按需） */
    private Map<Long, GsReportVersion> latestVersions(List<Long> taskIds, boolean withModuleScores) {
        Map<Long, GsReportVersion> map = new HashMap<>();
        LambdaQueryWrapper<GsReportVersion> lqw = new LambdaQueryWrapper<GsReportVersion>()
            .in(GsReportVersion::getTaskId, taskIds);
        if (withModuleScores) {
            lqw.select(GsReportVersion::getTaskId, GsReportVersion::getVersionNo, GsReportVersion::getTotal,
                GsReportVersion::getModuleScores);
        } else {
            lqw.select(GsReportVersion::getTaskId, GsReportVersion::getVersionNo, GsReportVersion::getTotal);
        }
        for (GsReportVersion v : reportMapper.selectList(lqw)) {
            map.merge(v.getTaskId(), v, (a, b) -> a.getVersionNo() >= b.getVersionNo() ? a : b);
        }
        return map;
    }

    private Map<Long, Integer> publishedCounts(List<Long> taskIds) {
        Map<Long, Integer> map = new HashMap<>();
        for (Map<String, Object> g : fileMapper.selectMaps(new QueryWrapper<GsReportFile>()
            .select("task_id", "count(*) as c").in("task_id", taskIds)
            .eq("status", GsReportFileStatus.PUBLISHED).groupBy("task_id"))) {
            map.put(((Number) g.get("task_id")).longValue(), ((Number) g.get("c")).intValue());
        }
        return map;
    }

    // ---------------------------------------------------------------- 单店报告

    /**
     * 单店报告。{@code versionNo} 为空取最新版本。客户看不到 hiddenFromClient 的题（模块分、总分不变），
     * 员工能看到并带标记。口述记录是内部资料，不返回
     */
    public GsReportDetailVo detail(Long taskId, Integer versionNo) {
        GsReportAccess.Scope scope = access.scope();
        GsTask task = access.requireReleasedTask(taskId, scope);
        List<GsReportVersion> versions = reportMapper.selectList(new LambdaQueryWrapper<GsReportVersion>()
            .select(GsReportVersion::getVersionNo, GsReportVersion::getSource, GsReportVersion::getTotal,
                GsReportVersion::getCreateTime)
            .eq(GsReportVersion::getTaskId, taskId).orderByAsc(GsReportVersion::getVersionNo));
        if (versions.isEmpty()) {
            throw new ServiceException(GsReportAccess.NOT_FOUND);
        }
        int wanted = versionNo != null ? versionNo : versions.get(versions.size() - 1).getVersionNo();
        if (versions.stream().noneMatch(v -> v.getVersionNo() == wanted)) {
            throw new ServiceException("报告版本不存在");
        }
        GsReportVersion cur = reportMapper.selectOne(new LambdaQueryWrapper<GsReportVersion>()
            .eq(GsReportVersion::getTaskId, taskId).eq(GsReportVersion::getVersionNo, wanted), false);
        if (cur == null) {
            throw new ServiceException("报告版本不存在");
        }
        GsRound round = data.roundOf(task);
        BigDecimal passLine = GsReportRules.passLineOf(round == null ? null : round.getConfigSnapshot());

        GsReportDetailVo vo = new GsReportDetailVo();
        vo.setTaskId(taskId);
        vo.setRoundId(task.getRoundId());
        vo.setRoundName(round == null ? null : round.getRoundName());
        vo.setStoreId(task.getStoreId());
        vo.setStoreCode(task.getStoreCode());
        vo.setStoreName(task.getStoreName());
        vo.setProvince(task.getProvince());
        vo.setCity(task.getCity());
        vo.setRegion(task.getRegion());
        vo.setSubRegion(task.getSubRegion());
        vo.setAddress(task.getAddress());
        vo.setReleasedTime(task.getReleasedTime());
        vo.setVersionNo(cur.getVersionNo());
        vo.setTotal(cur.getTotal());
        vo.setPassLine(passLine);
        vo.setPassed(GsReportRules.isPassed(cur.getTotal(), passLine));
        vo.setAudioAllowed(scope.audioAllowed());
        vo.setAttachmentAllowed(scope.attachmentAllowed());
        for (GsReportVersion v : versions) {
            GsReportDetailVo.VersionRow row = new GsReportDetailVo.VersionRow();
            row.setVersionNo(v.getVersionNo());
            row.setSource(v.getSource());
            row.setTotal(v.getTotal());
            row.setCreateTime(v.getCreateTime());
            vo.getVersions().add(row);
        }

        QuestionnaireSchema schema = data.version(cur.getVersionId()).schema();
        Map<String, Object> answers = asMap(GsReviewData.parse(cur.getAnswers()));
        Map<String, Object> questionScores = asMap(GsReviewData.parse(cur.getQuestionScores()));
        Map<String, Object> moduleScores = asMap(GsReviewData.parse(cur.getModuleScores()));
        Set<String> skipped = new HashSet<>();
        if (GsReviewData.parse(cur.getSkipped()) instanceof List<?> l) {
            l.forEach(o -> skipped.add(String.valueOf(o)));
        }
        Map<String, List<GsReportDetailVo.AttachmentRow>> attachments = attachmentsOf(task);

        vo.getModules().addAll(buildModules(schema, answers, questionScores, moduleScores, skipped, attachments, scope));
        if (scope.staff()) {
            vo.getFiles().addAll(publishedFiles(taskId));
        }
        vo.setAppeal(appealService.reportInfo(task, round, scope));
        return vo;
    }

    /**
     * 按问卷结构组装模块与题目。客户（staff = false）看不到 hiddenFromClient 的题，模块分不受影响；
     * 员工保留这些题并带 hiddenFromClient 标记
     */
    static List<GsReportDetailVo.ModuleRow> buildModules(QuestionnaireSchema schema, Map<String, Object> answers,
                                                         Map<String, Object> questionScores, Map<String, Object> moduleScores,
                                                         Set<String> skipped,
                                                         Map<String, List<GsReportDetailVo.AttachmentRow>> attachments,
                                                         GsReportAccess.Scope scope) {
        boolean staff = scope.staff();
        List<GsReportDetailVo.ModuleRow> modules = new ArrayList<>();
        for (QuestionnaireSchema.Module m : schema.modules()) {
            GsReportDetailVo.ModuleRow mr = new GsReportDetailVo.ModuleRow();
            mr.setModuleKey(m.key);
            mr.setTitle(m.title);
            mr.setScore(decimal(moduleScores.get(m.key)));
            List<QuestionnaireSchema.Question> visible = m.questions.stream()
                .filter(q -> staff || !q.hiddenFromClient).toList();
            // 模块是否整体跳过只按调用者看得到的题算，不泄露隐藏题的情况
            mr.setSkipped(!visible.isEmpty() && visible.stream().allMatch(q -> skipped.contains(q.key)));
            for (QuestionnaireSchema.Question q : visible) {
                boolean isSkipped = skipped.contains(q.key);
                // 被跳过的题不返回附件
                mr.getQuestions().add(questionRow(q, answers.get(q.key), questionScores.get(q.key), isSkipped,
                    isSkipped ? List.of() : attachments.getOrDefault(q.key, List.of()), scope));
            }
            modules.add(mr);
        }
        return modules;
    }

    private static GsReportDetailVo.QuestionRow questionRow(QuestionnaireSchema.Question q, Object answer, Object score,
                                                            boolean skipped, List<GsReportDetailVo.AttachmentRow> attachments,
                                                            GsReportAccess.Scope scope) {
        boolean staff = scope.staff();
        GsReportDetailVo.QuestionRow r = new GsReportDetailVo.QuestionRow();
        r.setQuestionKey(q.key);
        r.setTitle(q.title);
        r.setKind(q.kind);
        r.setSkipped(skipped);
        r.setScore(skipped ? null : decimal(score));
        // 旧报告里的选答题可能已有得分，展示原快照，不按新规则抹掉历史分值。
        r.setMaxScore(q.required || r.getScore() != null ? q.score : null);
        r.setAnswerText(skipped ? null : GsReportRules.displayText(q, valueOf(answer)));
        if (staff) {
            r.setHiddenFromClient(q.hiddenFromClient);
        }
        List<GsReportDetailVo.AttachmentRow> rows = new ArrayList<>();
        for (GsReportDetailVo.AttachmentRow a : attachments) {
            rows.add(maskAttachment(a, scope));
        }
        r.setAttachments(rows);
        return r;
    }

    /** 无权限的附件不下发真实文件名与大小 */
    static GsReportDetailVo.AttachmentRow maskAttachment(GsReportDetailVo.AttachmentRow a, GsReportAccess.Scope scope) {
        boolean allowed = scope.staff() || (Boolean.TRUE.equals(a.getAudio()) ? scope.audioAllowed() : scope.attachmentAllowed());
        GsReportDetailVo.AttachmentRow r = new GsReportDetailVo.AttachmentRow();
        r.setAttachmentId(a.getAttachmentId());
        r.setContentType(a.getContentType());
        r.setAudio(a.getAudio());
        r.setAllowed(allowed);
        r.setFileName(allowed ? a.getFileName() : (Boolean.TRUE.equals(a.getAudio()) ? "录音" : "附件"));
        r.setFileSize(allowed ? a.getFileSize() : null);
        r.setCleared(a.getCleared());
        return r;
    }

    /** 快照里每题是 {value, judged, layer, skipped}，取其中的 value 作为最终答案 */
    private static Object valueOf(Object snapshotEntry) {
        return snapshotEntry instanceof Map<?, ?> m ? m.get("value") : null;
    }

    /** 答卷当前已保存的附件，按题分组（只有元数据） */
    private Map<String, List<GsReportDetailVo.AttachmentRow>> attachmentsOf(GsTask task) {
        Map<String, List<GsReportDetailVo.AttachmentRow>> r = new LinkedHashMap<>();
        GsAnswerSheet sheet = data.sheetOf(task);
        if (sheet == null) {
            return r;
        }
        for (GsAttachment a : attachmentMapper.selectList(new LambdaQueryWrapper<GsAttachment>()
            .eq(GsAttachment::getSheetId, sheet.getSheetId())
            .in(GsAttachment::getStatus, GsAttachmentStatus.SAVED, GsAttachmentStatus.CLEARED)
            .orderByAsc(GsAttachment::getAttachmentId))) {
            GsReportDetailVo.AttachmentRow row = new GsReportDetailVo.AttachmentRow();
            row.setAttachmentId(a.getAttachmentId());
            row.setFileName(a.getFileName());
            row.setContentType(a.getContentType());
            row.setFileSize(a.getFileSize());
            row.setAudio(GsReportRules.isAudio(a.getContentType()));
            row.setCleared(GsAttachmentStatus.CLEARED.equals(a.getStatus()));
            r.computeIfAbsent(a.getQuestionKey(), k -> new ArrayList<>()).add(row);
        }
        return r;
    }

    /** 已发布的上传报告（当前版本） */
    private List<GsReportDetailVo.PublishedFileRow> publishedFiles(Long taskId) {
        List<GsReportFile> files = fileMapper.selectList(new LambdaQueryWrapper<GsReportFile>()
            .eq(GsReportFile::getTaskId, taskId).eq(GsReportFile::getStatus, GsReportFileStatus.PUBLISHED)
            .orderByAsc(GsReportFile::getFileId));
        List<GsReportDetailVo.PublishedFileRow> rows = new ArrayList<>();
        for (GsReportFile f : files) {
            GsReportFileVersion v = fileVersionMapper.selectOne(new LambdaQueryWrapper<GsReportFileVersion>()
                .eq(GsReportFileVersion::getFileId, f.getFileId())
                .eq(GsReportFileVersion::getVersionNo, f.getCurrentVersion()), false);
            if (v == null) {
                continue;
            }
            GsReportDetailVo.PublishedFileRow row = new GsReportDetailVo.PublishedFileRow();
            row.setFileId(f.getFileId());
            row.setTitle(f.getTitle());
            row.setVersionNo(v.getVersionNo());
            row.setFileName(v.getFileName());
            row.setContentType(v.getContentType());
            row.setFileSize(v.getFileSize());
            row.setPublishedTime(f.getPublishedTime());
            row.setPreviewable(GsReportFileRules.previewable(v.getContentType()));
            rows.add(row);
        }
        return rows;
    }

    // ---------------------------------------------------------------- 附件

    /**
     * 校验并返回可访问的附件：任务已放行、门店在范围内、附件属于当前答卷、题目对客户可见、
     * 客户的录音与附件开关。无权限时报“没有查看录音的权限”或“没有查看附件的权限”
     */
    public GsAttachment requireAccessibleAttachment(Long id) {
        GsReportAccess.Scope scope = access.scope();
        GsAttachment a = id == null ? null : attachmentMapper.selectOne(new LambdaQueryWrapper<GsAttachment>()
            .eq(GsAttachment::getAttachmentId, id)
            .in(GsAttachment::getStatus, GsAttachmentStatus.SAVED, GsAttachmentStatus.CLEARED), false);
        if (a == null) {
            throw new ServiceException(GsReportAccess.NOT_FOUND);
        }
        GsTask task = access.requireReleasedTask(a.getTaskId(), scope);
        GsAnswerSheet sheet = data.sheetOf(task);
        if (sheet == null || !sheet.getSheetId().equals(a.getSheetId())) {
            throw new ServiceException(GsReportAccess.NOT_FOUND);
        }
        if (!scope.staff()) {
            QuestionnaireSchema schema = data.version(task.getVersionId()).schema();
            boolean visible = schema.questions().stream()
                .anyMatch(q -> q.key.equals(a.getQuestionKey()) && !q.hiddenFromClient);
            if (!visible) {
                throw new ServiceException(GsReportAccess.NOT_FOUND);
            }
        }
        GsReportRules.checkAttachment(scope.staff(), scope.audioAllowed(), scope.attachmentAllowed(), a.getContentType());
        // 权限都通过后再提示已清理，不向无权限的人透露
        if (GsAttachmentStatus.CLEARED.equals(a.getStatus())) {
            throw new ServiceException(GsRetentionRules.CLEARED_MESSAGE);
        }
        return a;
    }

    /** 附件地址：S3 为预签名地址（1 小时），本地模式为 {@code /gs/report/attachments/{id}/content} */
    public GsReportUrlVo attachmentUrl(Long id) {
        GsAttachment a = requireAccessibleAttachment(id);
        if (!store.mode().equals(a.getStore())) {
            throw new ServiceException("附件文件暂不可用");
        }
        String url = store.presignDownload(a.getObjectKey(), URL_TTL);
        GsReportUrlVo vo = new GsReportUrlVo();
        vo.setUrl(url != null ? url : "/gs/report/attachments/" + a.getAttachmentId() + "/content");
        vo.setFileName(a.getFileName());
        vo.setContentType(a.getContentType());
        vo.setInline(true);
        return vo;
    }

    // ---------------------------------------------------------------- 汇总

    /** 汇总各行。dimension 取 national、region、subRegion、store */
    public GsReportSummaryVo summary(Long roundId, String dimension) {
        GsReportAccess.Scope scope = access.scope();
        DimSql dim = DimSql.of(dimension);
        GsRound round = requireRound(roundId);
        BigDecimal passLine = GsReportRules.passLineOf(round.getConfigSnapshot());
        GsReportSummaryVo vo = new GsReportSummaryVo();
        vo.setPassLine(passLine);
        if (scope.empty()) {
            return vo;
        }
        String tenantId = GsTenantGuard.requireBrandTenant();
        List<Map<String, Object>> raw = statMapper.summary(tenantId, roundId, passLine, scope.storeIds(),
            dim.keyExpr, dim.labelExpr, dim.regionExpr, dim.codeExpr, dim.groupBy);
        for (Map<String, Object> m : raw) {
            GsReportSummaryVo.Row row = summaryRow(m, dim.label(str(m.get("label"))));
            vo.getRows().add(row);
        }
        vo.getRows().sort(Comparator.comparing((GsReportSummaryVo.Row r) -> StrUtil.nullToEmpty(r.getRegion()))
            .thenComparing(r -> StrUtil.nullToEmpty(r.getStoreCode()))
            .thenComparing(r -> StrUtil.nullToEmpty(r.getLabel())));
        if (DIM_NATIONAL.equals(dimension) && round.getVersionId() != null) {
            for (QuestionnaireSchema.Module m : data.version(round.getVersionId()).schema().modules()) {
                GsReportSummaryVo.ModuleAverage ma = new GsReportSummaryVo.ModuleAverage();
                ma.setModuleKey(m.key);
                ma.setTitle(m.title);
                ma.setAvg(GsReportRules.scale2(statMapper.moduleAverage(tenantId, roundId, scope.storeIds(), m.key)));
                vo.getModuleAverages().add(ma);
            }
        }
        return vo;
    }

    /** 一行汇总：比率为百分数，分母为 0 时为 null；平均分保留 2 位小数 */
    static GsReportSummaryVo.Row summaryRow(Map<String, Object> m, String label) {
        long taskCount = num(m.get("task_count"));
        long released = num(m.get("released_count"));
        long pass = num(m.get("pass_count"));
        GsReportSummaryVo.Row row = new GsReportSummaryVo.Row();
        row.setKey(str(m.get("k")));
        row.setLabel(label);
        row.setRegion(emptyToNull(str(m.get("region"))));
        row.setStoreCode(emptyToNull(str(m.get("store_code"))));
        row.setTaskCount(taskCount);
        row.setReleasedCount(released);
        row.setCompletionRate(GsReportRules.rate(released, taskCount));
        row.setAvgTotal(GsReportRules.scale2(decimal(m.get("avg_total"))));
        row.setPassCount(pass);
        row.setPassRate(GsReportRules.rate(pass, released));
        return row;
    }

    /** 汇总导出行，与 {@link #summary} 同一份数据 */
    public List<GsReportSummaryExportVo> summaryExport(Long roundId, String dimension) {
        List<GsReportSummaryExportVo> list = new ArrayList<>();
        for (GsReportSummaryVo.Row r : summary(roundId, dimension).getRows()) {
            GsReportSummaryExportVo e = new GsReportSummaryExportVo();
            e.setLabel(r.getLabel());
            e.setRegion(r.getRegion());
            e.setStoreCode(r.getStoreCode());
            e.setTaskCount(r.getTaskCount());
            e.setReleasedCount(r.getReleasedCount());
            e.setCompletionRate(r.getCompletionRate());
            e.setAvgTotal(r.getAvgTotal());
            e.setPassCount(r.getPassCount());
            e.setPassRate(r.getPassRate());
            list.add(e);
        }
        return list;
    }

    /** 单店明细导出行：某轮已放行任务（客户只含授权门店），与列表同一过滤条件，分批读取 */
    public List<GsReportTaskExportVo> taskExport(Long roundId) {
        GsReportAccess.Scope scope = access.scope();
        GsRound round = requireRound(roundId);
        List<GsReportTaskExportVo> out = new ArrayList<>();
        if (scope.empty()) {
            return out;
        }
        BigDecimal passLine = GsReportRules.passLineOf(round.getConfigSnapshot());
        Map<String, String> moduleTitles = new HashMap<>();
        if (round.getVersionId() != null) {
            data.version(round.getVersionId()).schema().modules().forEach(m -> moduleTitles.put(m.key, m.title));
        }
        GsReportQueryBo bo = new GsReportQueryBo();
        bo.setRoundId(roundId);
        long afterId = 0;
        while (true) {
            List<GsTask> batch = taskMapper.selectList(releasedTasks(scope, bo).gt(GsTask::getTaskId, afterId)
                .orderByAsc(GsTask::getTaskId).last("limit " + EXPORT_BATCH));
            if (batch.isEmpty()) {
                break;
            }
            Map<Long, GsReportVersion> latest = latestVersions(batch.stream().map(GsTask::getTaskId).toList(), true);
            for (GsTask t : batch) {
                GsReportVersion v = latest.get(t.getTaskId());
                GsReportTaskExportVo e = new GsReportTaskExportVo();
                e.setStoreCode(t.getStoreCode());
                e.setStoreName(t.getStoreName());
                e.setProvince(t.getProvince());
                e.setCity(t.getCity());
                e.setRegion(t.getRegion());
                e.setSubRegion(t.getSubRegion());
                e.setTotal(v == null ? null : v.getTotal());
                e.setPassed(GsReportRules.isPassed(e.getTotal(), passLine) ? "是" : "否");
                e.setReleasedTime(t.getReleasedTime());
                e.setModuleScores(v == null ? "" : moduleScoreText(v.getModuleScores(), moduleTitles));
                out.add(e);
            }
            afterId = batch.get(batch.size() - 1).getTaskId();
        }
        return out;
    }

    /** 模块分文字：“迎宾：90；收银：80”，没有分值的模块略过 */
    static String moduleScoreText(String moduleScoresJson, Map<String, String> titles) {
        Map<String, Object> scores = asMap(GsReviewData.parse(moduleScoresJson));
        return scores.entrySet().stream().filter(e -> decimal(e.getValue()) != null)
            .map(e -> titles.getOrDefault(e.getKey(), e.getKey()) + "：" + decimal(e.getValue()).stripTrailingZeros().toPlainString())
            .collect(Collectors.joining("；"));
    }

    private GsRound requireRound(Long roundId) {
        GsRound round = roundId == null ? null : roundMapper.selectById(roundId);
        if (round == null) {
            throw new ServiceException("轮次不存在");
        }
        return round;
    }

    // ---------------------------------------------------------------- 工具

    /**
     * 汇总维度对应的 SQL 片段。只含写死的表达式，不拼接任何用户输入
     */
    private record DimSql(String keyExpr, String labelExpr, String regionExpr, String codeExpr, String groupBy,
                          String emptyLabel) {

        static DimSql of(String dimension) {
            if (dimension == null) {
                throw new ServiceException("维度只能是 national、region、subRegion、store");
            }
            return switch (dimension) {
                case DIM_NATIONAL -> new DimSql("'all'", "'全国'", "cast(null as varchar)", "cast(null as varchar)", null, null);
                case DIM_REGION -> new DimSql("coalesce(t.region, '')", "coalesce(t.region, '')", "cast(null as varchar)",
                    "cast(null as varchar)", "coalesce(t.region, '')", "未分区");
                case DIM_SUB_REGION -> new DimSql("coalesce(t.region, '') || '/' || coalesce(t.sub_region, '')",
                    "max(coalesce(t.sub_region, ''))", "max(coalesce(t.region, ''))", "cast(null as varchar)",
                    "coalesce(t.region, '') || '/' || coalesce(t.sub_region, '')", "未分小区");
                case DIM_STORE -> new DimSql("cast(t.store_id as varchar)", "max(t.store_name)", "max(t.region)",
                    "max(t.store_code)", "t.store_id", null);
                default -> throw new ServiceException("维度只能是 national、region、subRegion、store");
            };
        }

        String label(String raw) {
            return emptyLabel != null && StrUtil.isBlank(raw) ? emptyLabel : raw;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> ? (Map<String, Object>) o : new HashMap<>();
    }

    private static BigDecimal decimal(Object o) {
        return o instanceof Number n ? new BigDecimal(n.toString()) : null;
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static String emptyToNull(String s) {
        return StrUtil.isBlank(s) ? null : s;
    }
}
