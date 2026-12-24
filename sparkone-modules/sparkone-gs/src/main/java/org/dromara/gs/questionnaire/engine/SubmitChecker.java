package org.dromara.gs.questionnaire.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 提交检查（纯 Java）：用访问员作答算出跳过的题（{@link JumpEngine}），再检查没被跳过、对访问员可见的必答题。
 * 附件题必答时，至少要有一个已保存的附件；对访问员隐藏的题由 CK 作答，不在检查范围内。
 *
 * @author jin
 */
public final class SubmitChecker {

    /** 缺项 */
    public record Missing(String questionKey, String title, String reason) {
    }

    private SubmitChecker() {
    }

    /** 非附件题在逐题确认和最终交卷时使用相同的必答规则。 */
    public static boolean missingAnswer(QuestionnaireSchema.Question question, Object value) {
        return question.required && !AnswerValues.answered(value);
    }

    /**
     * @param answers         题目标识 -> 作答值（访问员层）
     * @param savedAttachments 题目标识 -> 已保存附件数
     */
    public static List<Missing> check(QuestionnaireSchema schema, Map<String, Object> answers,
                                      Map<String, Integer> savedAttachments) {
        Set<String> skipped = JumpEngine.compute(schema, answers).skipped();
        List<Missing> missing = new ArrayList<>();
        for (QuestionnaireSchema.Question q : schema.questions()) {
            if (q.hiddenFromVisitor || skipped.contains(q.key) || !q.required) {
                continue;
            }
            if (AnswerValueValidator.isAttachmentKind(q.kind)) {
                if (savedAttachments.getOrDefault(q.key, 0) <= 0) {
                    missing.add(new Missing(q.key, q.title, "未上传附件"));
                }
            } else if (missingAnswer(q, answers.get(q.key))) {
                missing.add(new Missing(q.key, q.title, "未作答"));
            }
        }
        return missing;
    }
}
