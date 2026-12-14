package org.dromara.gs.review.ai;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 模拟 AI：成功时得分为满分的 80%（四舍五入到 2 位小数）；模拟状态为失败时一律返回失败。
 * 状态只在 {@code gs.ai.mode=mock} 时有意义，开发环境可通过接口切换
 *
 * @author jin
 */
@Component
public class GsMockAiScorer implements GsAiScorer {

    private static final BigDecimal RATIO = new BigDecimal("0.8");

    private final AtomicBoolean failing = new AtomicBoolean(false);

    /** 切换模拟状态：true 为失败 */
    public void setFailing(boolean failing) {
        this.failing.set(failing);
    }

    public boolean isFailing() {
        return failing.get();
    }

    @Override
    public Result score(Request request) {
        if (failing.get()) {
            return Result.fail("模拟 AI 判定失败");
        }
        return Result.ok(mockScore(request.maxScore()), "模拟 AI 判定：满分的 80%");
    }

    /** 满分的 80%，四舍五入到 2 位小数 */
    static BigDecimal mockScore(BigDecimal max) {
        return max.multiply(RATIO).setScale(2, RoundingMode.HALF_UP);
    }
}
