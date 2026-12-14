package org.dromara.gs.dictation.service;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@Tag("dev")
@Tag("prod")
class GsDictationJudgeTest {

    private static GsDictationJudge.Call ok() {
        return GsDictationJudge.Call.ok(new GsDictationJudge.Texts("原文", "【整理】原文"));
    }

    @Test
    void successIsDoneWithTexts() {
        GsDictationJudge.Outcome o = GsDictationJudge.decide(0, GsDictationJudgeTest::ok);
        assertEquals("done", o.status());
        assertEquals("原文", o.transcript());
        assertEquals("【整理】原文", o.organized());
        assertEquals(1, o.attempts());
        assertNull(o.error());
    }

    @Test
    void explicitFailureIsFailedWithMessage() {
        GsDictationJudge.Outcome o = GsDictationJudge.decide(0, () -> GsDictationJudge.Call.fail("模拟转写失败"));
        assertEquals("failed", o.status());
        assertEquals("模拟转写失败", o.error());
        assertEquals("口述转写暂不可用，请手工填写",
            GsDictationJudge.decide(0, () -> GsDictationJudge.Call.fail(" ")).error());
        assertEquals("failed", GsDictationJudge.decide(0, () -> null).status());
    }

    @Test
    void exceptionCountsAttemptsAndFailsOnThird() {
        GsDictationJudge.Outcome first = GsDictationJudge.decide(0, () -> {
            throw new IllegalStateException("超时");
        });
        assertEquals("transcribing", first.status());
        assertEquals(1, first.attempts());
        GsDictationJudge.Outcome second = GsDictationJudge.decide(1, () -> {
            throw new IllegalStateException("超时");
        });
        assertEquals("transcribing", second.status());
        assertEquals(2, second.attempts());
        GsDictationJudge.Outcome third = GsDictationJudge.decide(GsDictationJudge.MAX_ATTEMPTS - 1, () -> {
            throw new IllegalStateException("超时");
        });
        assertEquals("failed", third.status());
        assertEquals(3, third.attempts());
    }

    @Test
    void retrySucceedingAfterEarlierExceptionsIsDone() {
        assertEquals("done", GsDictationJudge.decide(2, GsDictationJudgeTest::ok).status());
    }
}
