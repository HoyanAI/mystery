package org.dromara.gs.exam.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * 考试判分（不依赖 Spring）。所选与正确答案完全一致才得分，漏选、多选、错选都不得分。
 * 不复用问卷的 ScoreEngine：它对多选题按所选选项分值求和再封顶，全选就能拿满分
 *
 * @author jin
 */
public final class ExamGrader {

    /**
     * @param score     得分
     * @param total     满分
     * @param passed    是否通过
     * @param wrongKeys 答错或没答的题目标识，按题目顺序
     */
    public record Result(int score, int total, boolean passed, List<String> wrongKeys) {
    }

    private ExamGrader() {
    }

    /**
     * @param answers  题目标识对应所选选项值
     * @param passRate 及格线百分比（1 到 100）
     */
    public static Result grade(List<ExamQuestion> questions, Map<String, List<String>> answers, int passRate) {
        int score = 0;
        int total = 0;
        List<String> wrong = new ArrayList<>();
        for (ExamQuestion q : questions) {
            total += q.score();
            List<String> chosen = answers == null ? null : answers.get(q.key());
            if (chosen != null && !q.answer().isEmpty() && new HashSet<>(chosen).equals(new HashSet<>(q.answer()))) {
                score += q.score();
            } else {
                wrong.add(q.key());
            }
        }
        // 用整数比较，避免除法取整把不及格算成及格
        boolean passed = total > 0 && score * 100L >= (long) total * passRate;
        return new Result(score, total, passed, List.copyOf(wrong));
    }
}
