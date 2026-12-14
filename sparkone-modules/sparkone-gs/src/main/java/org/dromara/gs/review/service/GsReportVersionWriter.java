package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.task.domain.GsTask;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 放行与申诉改分共用的“读取作答、合成计分、生成报告版本”。
 * 调用方须已在任务所属租户的上下文与事务里；版本号取当前最大加一，{@code (tenant_id, task_id, version_no)} 唯一约束兜底
 *
 * @author jin
 */
@Component
@RequiredArgsConstructor
public class GsReportVersionWriter {

    private final GsReviewData data;
    private final GsReportVersionMapper reportMapper;

    /**
     * 任务的作答来源
     *
     * @param sheet   承接人的答卷
     * @param version 问卷版本（含完整结构）
     * @param items   答卷的全部作答行（各层）
     */
    public record Source(GsAnswerSheet sheet, GsReviewData.VersionInfo version, List<GsAnswerItem> items) {
    }

    /** 读取任务的答卷、问卷版本与全部作答；没有答卷时报错 */
    public Source load(GsTask task) {
        GsAnswerSheet sheet = data.sheetOf(task);
        if (sheet == null) {
            throw new ServiceException("任务尚未提交作答");
        }
        GsReviewData.VersionInfo version = data.version(task.getVersionId());
        List<GsAnswerItem> items = data.itemsBySheet(List.of(sheet.getSheetId())).getOrDefault(sheet.getSheetId(), List.of());
        return new Source(sheet, version, items);
    }

    /** 按数据库里的各层作答合成最终值并计分 */
    public FinalAnswerComposer.Result compose(Source source) {
        return FinalAnswerComposer.compose(source.version().schema(), GsReviewData.layers(source.items()), source.version().scoreMode());
    }

    /**
     * 插入一个报告版本（只插入不修改）
     *
     * @param source   release 或 appeal
     * @param appealId 申诉改分的申诉编号，放行为 null
     */
    public GsReportVersion insert(GsTask task, GsReviewData.VersionInfo version, FinalAnswerComposer.Result c,
                                  String source, Long appealId) {
        GsReportVersion report = new GsReportVersion();
        report.setTenantId(task.getTenantId());
        report.setTaskId(task.getTaskId());
        report.setVersionNo(nextVersionNo(task.getTaskId()));
        report.setSource(source);
        report.setAppealId(appealId);
        report.setVersionId(version.versionId());
        report.setAnswers(QuestionnaireJson.write(answersSnapshot(c)));
        report.setQuestionScores(QuestionnaireJson.write(c.score().questionScores()));
        report.setModuleScores(QuestionnaireJson.write(c.moduleScores()));
        report.setSkipped(QuestionnaireJson.write(c.skipped()));
        report.setTotal(c.total() == null ? null : BigDecimal.valueOf(c.total()));
        report.setScoreMode(version.scoreMode());
        report.setCreatedBy(currentUserId());
        reportMapper.insert(report);
        return report;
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
