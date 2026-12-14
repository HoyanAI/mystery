package org.dromara.gs.review.ai;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * AI 模拟与重试裁决
 */
@Tag("dev")
@Tag("prod")
class GsAiJudgeTest {

    private final GsMockAiScorer mock = new GsMockAiScorer();

    private GsAiScorer.Request req(String max) {
        return new GsAiScorer.Request(1L, "q_b", "text", "题", "答案", new BigDecimal(max));
    }

    @Test
    void mockScoresEightyPercentRoundedToTwoDecimals() {
        assertEquals(new BigDecimal("8.00"), mock.score(req("10")).score());
        assertEquals(new BigDecimal("16.00"), mock.score(req("20")).score());
        // 3.33 x 0.8 = 2.664 -> 2.66；2.5 x 0.8 = 2.00；0.07 x 0.8 = 0.056 -> 0.06
        assertEquals(new BigDecimal("2.66"), mock.score(req("3.33")).score());
        assertEquals(new BigDecimal("2.00"), mock.score(req("2.5")).score());
        assertEquals(new BigDecimal("0.06"), mock.score(req("0.07")).score());
    }

    @Test
    void mockFailsWhenSwitchedToFailing() {
        mock.setFailing(true);
        GsAiScorer.Result r = mock.score(req("10"));
        assertEquals(false, r.ok());
        mock.setFailing(false);
        assertEquals(true, mock.score(req("10")).ok());
    }

    @Test
    void okOutcomeIsCappedToMax() {
        GsAiJudge.Outcome o = GsAiJudge.decide(0, new BigDecimal("10"), () -> GsAiScorer.Result.ok(new BigDecimal("12"), "x"));
        assertEquals("ok", o.status());
        assertEquals(new BigDecimal("10"), o.score());
        assertEquals(1, o.attempts());
    }

    @Test
    void explicitFailureIsFailedImmediately() {
        GsAiJudge.Outcome o = GsAiJudge.decide(0, BigDecimal.TEN, () -> GsAiScorer.Result.fail("模型拒绝"));
        assertEquals("failed", o.status());
        assertNull(o.score());
        assertEquals("模型拒绝", o.comment());
    }

    @Test
    void exceptionsRetryUntilAttemptsExhausted() {
        GsAiJudge.Outcome first = GsAiJudge.decide(0, BigDecimal.TEN, () -> {
            throw new IllegalStateException("超时");
        });
        assertEquals("pending", first.status());
        assertEquals(1, first.attempts());
        GsAiJudge.Outcome second = GsAiJudge.decide(first.attempts(), BigDecimal.TEN, () -> {
            throw new IllegalStateException("超时");
        });
        assertEquals("pending", second.status());
        assertEquals(2, second.attempts());
        GsAiJudge.Outcome third = GsAiJudge.decide(second.attempts(), BigDecimal.TEN, () -> {
            throw new IllegalStateException("超时");
        });
        assertEquals("failed", third.status());
        assertEquals(GsAiJudge.MAX_ATTEMPTS, third.attempts());
    }

    @Test
    void retryCanSucceedAfterFailures() {
        GsAiJudge.Outcome o = GsAiJudge.decide(2, BigDecimal.TEN, () -> GsAiScorer.Result.ok(new BigDecimal("8"), null));
        assertEquals("ok", o.status());
        assertEquals(3, o.attempts());
    }
}
