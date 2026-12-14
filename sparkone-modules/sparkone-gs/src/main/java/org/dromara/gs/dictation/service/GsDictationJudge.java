package org.dromara.gs.dictation.service;

import org.dromara.gs.dictation.GsDictationStatus;

import java.util.function.Supplier;

/**
 * 一次转写与整理调用的结果裁决（纯函数，同 AI 判定的写法）：
 * 成功落 done；明确失败直接落 failed；抛异常记一次尝试，累计达到 {@link #MAX_ATTEMPTS} 次落 failed，否则保持 transcribing 等重试
 *
 * @author jin
 */
public final class GsDictationJudge {

    /** 最多尝试次数（含首次异步处理），用尽仍异常就记为 failed */
    public static final int MAX_ATTEMPTS = 3;
    /** 失败的默认提示 */
    public static final String DEFAULT_ERROR = "口述转写暂不可用，请手工填写";

    /** 转写加整理的成功结果 */
    public record Texts(String transcript, String organized) {
    }

    /** 失败或成功的结果。Result 的 ok 为 false 时带 error */
    public record Call(boolean ok, Texts texts, String error) {
        public static Call ok(Texts texts) {
            return new Call(true, texts, null);
        }

        public static Call fail(String error) {
            return new Call(false, null, error);
        }
    }

    /**
     * @param status     done、failed、transcribing
     * @param transcript 成功时的原文
     * @param organized  成功时的整理结果
     * @param error      失败原因
     * @param attempts   累计尝试次数
     */
    public record Outcome(String status, String transcript, String organized, String error, int attempts) {
    }

    private GsDictationJudge() {
    }

    public static Outcome decide(int priorAttempts, Supplier<Call> call) {
        int attempts = priorAttempts + 1;
        try {
            Call r = call.get();
            if (r != null && r.ok() && r.texts() != null && r.texts().transcript() != null && r.texts().organized() != null) {
                return new Outcome(GsDictationStatus.DONE, r.texts().transcript(), r.texts().organized(), null, attempts);
            }
            String err = r == null || r.error() == null || r.error().isBlank() ? DEFAULT_ERROR : r.error();
            return new Outcome(GsDictationStatus.FAILED, null, null, err, attempts);
        } catch (RuntimeException e) {
            if (attempts >= MAX_ATTEMPTS) {
                return new Outcome(GsDictationStatus.FAILED, null, null, DEFAULT_ERROR, attempts);
            }
            return new Outcome(GsDictationStatus.TRANSCRIBING, null, null, null, attempts);
        }
    }
}
