package org.dromara.gs.exam.engine;

import org.dromara.gs.exam.domain.GsExamAttempt;

import java.util.Comparator;
import java.util.List;

/**
 * 由考试记录推出当前情况（不依赖 Spring），访问员端和后台共用同一套判断
 *
 * @author jin
 */
public final class ExamStates {

    /** 没考过 */
    public static final String TODO = "todo";
    /** 考到一半 */
    public static final String DOING = "doing";
    /** 考过但没通过，还可以再考 */
    public static final String FAILED = "failed";
    /** 没通过且次数已用完 */
    public static final String EXHAUSTED = "exhausted";
    /** 已通过 */
    public static final String PASSED = "passed";
    /** 本轮未考，但在本项目通过过同一版本，可直接取得资格 */
    public static final String REUSABLE = "reusable";

    /**
     * @param state 当前情况
     * @param used  在当前版本上已交卷且未被重置的次数，用于判断次数上限
     * @param total 全部已交卷次数，用于展示
     */
    public record Progress(String state, int used, int total) {
    }

    private ExamStates() {
    }

    /** 同轮已有考试时续用原记录；若旧数据存在多条，按最早的记录确定续考入口 */
    public static GsExamAttempt ongoing(List<GsExamAttempt> attempts) {
        return attempts.stream()
            .filter(a -> GsExamAttempt.DOING.equals(a.getStatus()) && !Boolean.TRUE.equals(a.getVoided()))
            .min(Comparator.comparing(GsExamAttempt::getAttemptId)).orElse(null);
    }

    /** 次数仍按各份试卷独立累计 */
    public static List<GsExamAttempt> inPaper(List<GsExamAttempt> attempts, Long paperId) {
        return attempts.stream().filter(a -> paperId.equals(a.getPaperId())).toList();
    }

    /** 考试中优先继续考试，已取得资格时不再显示可免考 */
    public static Progress withReuse(Progress progress, boolean reusable) {
        if (reusable && !PASSED.equals(progress.state()) && !DOING.equals(progress.state())) {
            return new Progress(REUSABLE, progress.used(), progress.total());
        }
        return progress;
    }

    /**
     * 次数上限按版本分别计算：换版通常是为了修正题目，换版后重新获得全部次数
     *
     * @param attempts    同一人、同一试卷、同一轮次的全部记录
     * @param versionId   当前版本
     * @param maxAttempts 当前版本的次数上限，0 不限
     */
    public static Progress of(List<GsExamAttempt> attempts, Long versionId, int maxAttempts) {
        int used = 0;
        int total = 0;
        boolean doing = false;
        boolean passed = false;
        for (GsExamAttempt a : attempts) {
            if (GsExamAttempt.DOING.equals(a.getStatus())) {
                doing = true;
                continue;
            }
            total++;
            passed |= Boolean.TRUE.equals(a.getPassed());
            if (!Boolean.TRUE.equals(a.getVoided()) && versionId.equals(a.getVersionId())) {
                used++;
            }
        }
        String state = passed ? PASSED : doing ? DOING : maxAttempts > 0 && used >= maxAttempts ? EXHAUSTED
            : total > 0 ? FAILED : TODO;
        return new Progress(state, used, total);
    }
}
