package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.domain.GsAnswerSubmission;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.answer.mapper.GsAnswerSubmissionMapper;
import org.dromara.gs.answer.service.GsAnswerSubmissions;
import org.dromara.gs.questionnaire.domain.GsQuestionnaireVersion;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireVersionMapper;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 审核与评分用到的数据读取：问卷版本（含完整结构，含对访问员隐藏的题）、承接人的答卷、各层作答。
 * 都在调用方已进入的租户上下文里执行
 *
 * @author jin
 */
@Component
@RequiredArgsConstructor
public class GsReviewData {

    /** 问卷版本的解析结果 */
    public record VersionInfo(Long versionId, QuestionnaireSchema schema, String scoreMode) {
    }

    private final GsQuestionnaireVersionMapper versionMapper;
    private final GsAnswerSheetMapper sheetMapper;
    private final GsAnswerItemMapper itemMapper;
    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final GsAnswerSubmissionMapper submissionMapper;

    /**
     * 锁任务行（空更新取得行锁）再读取最新状态。与同一任务上的其他审核写入、撤回、取消串行。
     * 租户条件由框架自动加，别的租户的任务按不存在处理
     */
    public GsTask lockTask(Long taskId) {
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, taskId).setSql("status = status"));
        GsTask task = rows == 0 ? null : taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("任务不存在");
        }
        return task;
    }

    /** 不加锁读取任务（只读接口用），不存在或不属于当前租户时报错 */
    public GsTask requireTask(Long taskId) {
        GsTask task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new ServiceException("任务不存在");
        }
        return task;
    }

    /** 任务所属轮次，没有返回 null */
    public GsRound roundOf(GsTask task) {
        return task.getRoundId() == null ? null : roundMapper.selectById(task.getRoundId());
    }

    /** 按编号取轮次，没有返回 null */
    public GsRound roundOfId(Long roundId) {
        return roundId == null ? null : roundMapper.selectById(roundId);
    }

    /** 版本的完整结构与计分模式（取版本快照里的 score_mode） */
    public VersionInfo version(Long versionId) {
        GsQuestionnaireVersion v = versionMapper.selectById(versionId);
        if (v == null) {
            throw new ServiceException("问卷版本不存在");
        }
        return new VersionInfo(versionId, QuestionnaireSchemaParser.parse(v.getRenderSchema()), v.getScoreMode());
    }

    /** 任务当前承接人的答卷，没有返回 null */
    public GsAnswerSheet sheetOf(GsTask task) {
        if (task.getVisitorId() == null) {
            return null;
        }
        return sheetMapper.selectOne(new LambdaQueryWrapper<GsAnswerSheet>()
            .eq(GsAnswerSheet::getTaskId, task.getTaskId())
            .eq(GsAnswerSheet::getVisitorId, task.getVisitorId()), false);
    }

    /** 补正会清除旧判定。只比当前答卷最近两次正式提交，缺失旧快照时不推断变化。 */
    Set<String> changedQuestions(GsAnswerSheet sheet) {
        Integer count = sheet.getSubmitCount();
        if (!GsSheetStatus.SUBMITTED.equals(sheet.getStatus()) || count == null || count < 2) {
            return Set.of();
        }
        var snapshots = submissionMapper.selectList(new LambdaQueryWrapper<GsAnswerSubmission>()
            .eq(GsAnswerSubmission::getSheetId, sheet.getSheetId())
            .in(GsAnswerSubmission::getSubmitNo, count - 1, count));
        if (snapshots.size() != 2) {
            return Set.of();
        }
        var first = submissionValues(snapshots.getFirst());
        var second = submissionValues(snapshots.getLast());
        Set<String> changed = new HashSet<>(first.keySet());
        changed.addAll(second.keySet());
        changed.removeIf(key -> Objects.equals(first.get(key), second.get(key)));
        return changed;
    }

    /** 普通题比较作答内容，附件题比较文件编号集合，忽略文件顺序及空答案占位。 */
    private static Map<String, Object> submissionValues(GsAnswerSubmission snapshot) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (var field : QuestionnaireJson.read(snapshot.getAnswers()).properties()) {
            if (!field.getValue().isNull()) {
                values.put(field.getKey(), field.getValue());
            }
        }
        Map<String, Set<Long>> files = new LinkedHashMap<>();
        for (var ref : GsAnswerSubmissions.attachmentRefs(snapshot)) {
            files.computeIfAbsent(ref.questionKey(), key -> new HashSet<>()).add(ref.attachmentId());
        }
        values.putAll(files);
        return values;
    }

    /** 若干答卷的全部作答，按答卷编号分组 */
    public Map<Long, List<GsAnswerItem>> itemsBySheet(Collection<Long> sheetIds) {
        Map<Long, List<GsAnswerItem>> r = new LinkedHashMap<>();
        if (sheetIds.isEmpty()) {
            return r;
        }
        for (GsAnswerItem it : itemMapper.selectList(new LambdaQueryWrapper<GsAnswerItem>()
            .in(GsAnswerItem::getSheetId, sheetIds))) {
            r.computeIfAbsent(it.getSheetId(), k -> new ArrayList<>()).add(it);
        }
        return r;
    }

    /** 作答行转为合成用的分层结构（题目标识 -> 各层） */
    public static Map<String, List<FinalAnswerComposer.LayerItem>> layers(List<GsAnswerItem> items) {
        Map<String, List<FinalAnswerComposer.LayerItem>> r = new LinkedHashMap<>();
        if (items == null) {
            return r;
        }
        for (GsAnswerItem it : items) {
            r.computeIfAbsent(it.getQuestionKey(), k -> new ArrayList<>()).add(toLayerItem(it));
        }
        return r;
    }

    public static FinalAnswerComposer.LayerItem toLayerItem(GsAnswerItem it) {
        Date t = it.getUpdateTime() != null ? it.getUpdateTime() : it.getCreateTime();
        return new FinalAnswerComposer.LayerItem(it.getLayer(), it.getJudgeStatus(), parse(it.getValue()),
            t == null ? 0L : t.getTime());
    }

    /** 作答 JSON 文本转对象（Map、List、数值、字符串、null） */
    public static Object parse(String json) {
        return json == null ? null : QuestionnaireJson.MAPPER.readValue(json, Object.class);
    }
}
