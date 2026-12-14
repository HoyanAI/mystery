package org.dromara.gs.questionnaire.engine;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 跳转引擎：前后端同一算法。
 * 题目按全局序列从前往后算一次：未被跳过的单选题，作答为带跳转的选项时，把它与目标题之间（不含两端）的题标记为跳过；
 * 目标为 {@code $end} 表示跳到序列末尾。已被跳过的题自身的跳转失效。某模块的题全部被跳过时，该模块整页略过。
 *
 * @author jin
 */
public final class JumpEngine {

    /** 计算结果 */
    public record Result(Set<String> skipped, Set<String> skippedModules) {
    }

    private JumpEngine() {
    }

    public static Result compute(QuestionnaireSchema schema, Map<String, Object> answers) {
        List<QuestionnaireSchema.Question> seq = schema.questions();
        Set<String> skipped = new LinkedHashSet<>();
        for (int i = 0; i < seq.size(); i++) {
            QuestionnaireSchema.Question q = seq.get(i);
            if (skipped.contains(q.key) || !"single".equals(q.kind) || q.jumps.isEmpty()) {
                continue;
            }
            String chosen = AnswerValues.asOptionValue(AnswerValues.content(answers.get(q.key)));
            String target = chosen == null ? null : q.jumps.get(chosen);
            if (target == null) {
                continue;
            }
            int t = schema.targetIndex(target);
            if (t <= i) {
                // 目标不存在或不在后面：发布检查会拦住，这里忽略
                continue;
            }
            for (int k = i + 1; k < t; k++) {
                skipped.add(seq.get(k).key);
            }
        }
        Set<String> skippedModules = new LinkedHashSet<>();
        for (QuestionnaireSchema.Module m : schema.modules()) {
            if (!m.questions.isEmpty() && new HashSet<>(skipped).containsAll(m.questions.stream().map(x -> x.key).toList())) {
                skippedModules.add(m.key);
            }
        }
        return new Result(skipped, skippedModules);
    }
}
