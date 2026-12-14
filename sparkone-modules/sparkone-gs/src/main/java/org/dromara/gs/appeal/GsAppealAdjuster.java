package org.dromara.gs.appeal;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.appeal.domain.bo.GsAppealAdjustBo;
import org.dromara.gs.questionnaire.engine.AnswerValueValidator;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.review.service.GsReviewService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 改分内容的校验与申诉层的合并（纯函数，不碰数据库）。
 * 校验规则同 B10 的 CK 判定：判定得分只能给“需要判定”的题且在 0 到满分之间、最多 2 位小数；新答案按题型规范化，附件题不能改
 *
 * @author jin
 */
public final class GsAppealAdjuster {

    /** 校验并规范化后的一题调整 */
    public record Change(String questionKey, BigDecimal judged, Object value, String comment) {
    }

    private GsAppealAdjuster() {
    }

    /** 校验改分内容，返回规范化后的调整列表（保持输入顺序） */
    public static List<Change> validate(QuestionnaireSchema schema, List<GsAppealAdjustBo.Item> items) {
        if (items == null || items.isEmpty()) {
            throw new ServiceException("请至少调整一题");
        }
        Map<String, QuestionnaireSchema.Question> questions = new HashMap<>();
        schema.questions().forEach(q -> questions.put(q.key, q));
        Set<String> seen = new LinkedHashSet<>();
        List<Change> r = new ArrayList<>();
        int index = 0;
        for (GsAppealAdjustBo.Item item : items) {
            index++;
            QuestionnaireSchema.Question q = questions.get(item.getQuestionKey());
            if (q == null) {
                throw new ServiceException("题目不存在：" + item.getQuestionKey());
            }
            if (!seen.add(q.key)) {
                throw new ServiceException("题目重复：" + q.title);
            }
            if (item.getJudged() != null) {
                GsReviewService.checkJudged(q, item.getJudged());
            }
            Object value = null;
            if (item.getValue() != null) {
                if (AnswerValueValidator.isAttachmentKind(q.kind)) {
                    throw new ServiceException("「" + q.title + "」是附件题，不能修改作答");
                }
                value = AnswerValueValidator.normalize(q, item.getValue());
            }
            if (item.getJudged() == null && value == null) {
                throw new ServiceException("第 " + index + " 项没有填写调整内容");
            }
            String comment = item.getComment() == null || item.getComment().isBlank() ? null : item.getComment().trim();
            r.add(new Change(q.key, item.getJudged(), value, comment));
        }
        return r;
    }

    /** 把调整合并进已有的申诉层作答值：新给的键覆盖，没给的键保留 */
    public static Map<String, Object> merge(Object existingValue, Change change) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (existingValue instanceof Map<?, ?> m) {
            m.forEach((k, v) -> merged.put(String.valueOf(k), v));
        }
        if (change.judged() != null) {
            merged.put("judged", change.judged());
        }
        if (change.value() != null) {
            merged.put("value", change.value());
        }
        return merged;
    }

    /**
     * 在各层作答上叠加调整后的申诉层（内存里，不写库），用于预览
     *
     * @param existing 题目标识 -&gt; 已有申诉层的作答值（没有的不放）
     */
    public static Map<String, List<FinalAnswerComposer.LayerItem>> overlay(Map<String, List<FinalAnswerComposer.LayerItem>> layers,
                                                                           Map<String, Object> existing, List<Change> changes, long now) {
        Map<String, List<FinalAnswerComposer.LayerItem>> r = new LinkedHashMap<>(layers);
        for (Change c : changes) {
            List<FinalAnswerComposer.LayerItem> list = new ArrayList<>();
            for (FinalAnswerComposer.LayerItem it : r.getOrDefault(c.questionKey(), List.of())) {
                if (!GsAnswerLayer.APPEAL.equals(it.layer())) {
                    list.add(it);
                }
            }
            list.add(new FinalAnswerComposer.LayerItem(GsAnswerLayer.APPEAL, null, merge(existing.get(c.questionKey()), c), now));
            r.put(c.questionKey(), list);
        }
        return r;
    }

    /** 已有申诉层的作答值（题目标识 -&gt; 解析后的值） */
    public static Map<String, Object> existingAppealValues(List<org.dromara.gs.answer.domain.GsAnswerItem> items) {
        Map<String, Object> r = new HashMap<>();
        for (org.dromara.gs.answer.domain.GsAnswerItem it : items) {
            if (GsAnswerLayer.APPEAL.equals(it.getLayer())) {
                r.put(it.getQuestionKey(), GsReviewData.parse(it.getValue()));
            }
        }
        return r;
    }

    /** 改分后的完整性检查：所有需要判定的题都要有最终值 */
    public static void requireComplete(QuestionnaireSchema schema, FinalAnswerComposer.Result c) {
        if (!c.complete()) {
            throw new ServiceException("改分后" + GsReviewService.missingMessage(schema, c.missing()));
        }
    }
}
