package org.dromara.gs.answer.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.questionnaire.engine.JumpEngine;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import tools.jackson.core.type.TypeReference;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 只按已确认的前缀推进，草稿变化不移动当前题。 */
public final class AnswerProgress {
    private AnswerProgress() {
    }

    public static Set<String> visibleKeys(QuestionnaireSchema schema, Map<String, Object> visitorAnswers) {
        Set<String> skipped = JumpEngine.compute(schema, visitorAnswers).skipped();
        Set<String> keys = new LinkedHashSet<>();
        for (var q : schema.questions()) {
            if (!q.hiddenFromVisitor && !skipped.contains(q.key)) {
                keys.add(q.key);
            }
        }
        return keys;
    }

    /** 指定题以外，原先跳过的后续题也作为候选。只有分支改变使它们实际可达时才会下发。 */
    public static String forReturn(QuestionnaireSchema schema, Map<String, Object> visitorAnswers,
                                   Collection<String> selectedKeys) {
        if (selectedKeys == null || selectedKeys.isEmpty()) {
            throw new ServiceException("请选择需要访问员补正的题目");
        }
        Set<String> selected = new HashSet<>(selectedKeys);
        Set<String> visible = visibleKeys(schema, visitorAnswers);
        if (selected.size() != selectedKeys.size() || !visible.containsAll(selected)) {
            throw new ServiceException("只能选择本次访问员可见的题目，且不能重复选择");
        }
        int first = selected.stream().mapToInt(schema::indexOf).min().orElseThrow();
        return QuestionnaireJson.write(schema.questions().stream().skip(first)
            .filter(q -> !q.hiddenFromVisitor && (selected.contains(q.key) || !visible.contains(q.key)))
            .map(q -> q.key).toList());
    }

    /** 旧草稿及旧整卷退回没有逐题确认信息，保留原答案，逐题重新确认。 */
    static List<String> pending(QuestionnaireSchema schema, GsAnswerSheet sheet) {
        if (sheet == null || sheet.getPendingQuestions() == null) {
            return schema.questions().stream().filter(q -> !q.hiddenFromVisitor).map(q -> q.key).toList();
        }
        return QuestionnaireJson.MAPPER.readValue(sheet.getPendingQuestions(), new TypeReference<List<String>>() { });
    }

    static String current(QuestionnaireSchema schema, GsAnswerSheet sheet) {
        List<String> keys = pending(schema, sheet);
        return keys.isEmpty() ? null : keys.getFirst();
    }

    static QuestionnaireSchema.Question requireCurrent(QuestionnaireSchema schema, GsAnswerSheet sheet, String key) {
        if (key == null || !key.equals(current(schema, sheet)) || schema.indexOf(key) < 0) {
            throw new ServiceException("当前题目已变化，请重新打开任务继续填写");
        }
        return schema.questions().get(schema.indexOf(key));
    }

    record Step(List<String> pending, Set<String> skipped) {
    }

    /** 只丢弃下一道待答题之前已确定跳过的题，保留更远处可能因后续补正而重新出现的分支。 */
    static Step advance(QuestionnaireSchema schema, GsAnswerSheet sheet, Map<String, Object> answers) {
        List<String> keys = pending(schema, sheet);
        Set<String> skipped = new LinkedHashSet<>(JumpEngine.compute(schema, answers).skipped());
        int next = 1;
        while (next < keys.size() && skipped.contains(keys.get(next))) {
            next++;
        }
        int end = next < keys.size() ? schema.indexOf(keys.get(next)) : schema.questions().size();
        int start = schema.indexOf(keys.getFirst());
        skipped.removeIf(key -> schema.indexOf(key) <= start || schema.indexOf(key) >= end);
        return new Step(keys.subList(next, keys.size()), skipped);
    }
}
