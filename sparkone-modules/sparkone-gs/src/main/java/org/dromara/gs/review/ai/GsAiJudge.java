package org.dromara.gs.review.ai;

import java.math.BigDecimal;
import java.util.function.Supplier;

/**
 * 一次 AI 判定调用的结果裁决（纯函数）：
 * 成功落 ok；明确失败直接落 failed（转 CK）；抛异常记一次尝试，累计达到 {@link #MAX_ATTEMPTS} 次落 failed，否则保持 pending 等重试
 *
 * @author jin
 */
public final class GsAiJudge {

    /** 最多尝试次数（含首次异步判定），用尽仍异常就记为 failed */
    public static final int MAX_ATTEMPTS = 3;

    /**
     * @param status   ok、failed、pending
     * @param score    成功时的得分
     * @param comment  说明
     * @param attempts 累计尝试次数
     */
    public record Outcome(String status, BigDecimal score, String comment, int attempts) {
    }

    private GsAiJudge() {
    }

    public static Outcome decide(int priorAttempts, BigDecimal maxScore, Supplier<GsAiScorer.Result> call) {
        int attempts = priorAttempts + 1;
        try {
            GsAiScorer.Result r = call.get();
            if (r != null && r.ok() && r.score() != null) {
                BigDecimal s = r.score().max(BigDecimal.ZERO).min(maxScore);
                return new Outcome("ok", s, r.comment(), attempts);
            }
            return new Outcome("failed", null, r == null || r.comment() == null ? "AI 判定失败，转 CK" : r.comment(), attempts);
        } catch (RuntimeException e) {
            if (attempts >= MAX_ATTEMPTS) {
                return new Outcome("failed", null, "AI 判定多次异常，转 CK", attempts);
            }
            return new Outcome("pending", null, null, attempts);
        }
    }
}
