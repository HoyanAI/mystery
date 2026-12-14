package org.dromara.gs.review.ai;

import java.math.BigDecimal;

/**
 * AI 判定接口。给一道 AI 计分题的作答打分。实现可以抛异常表示暂时失败（会按次数重试），
 * 也可以返回 {@link Result#fail} 表示明确失败（直接转 CK 判定）
 *
 * @author jin
 */
public interface GsAiScorer {

    /**
     * 判定请求
     *
     * @param answer   访问员（或 CK 修改后的）最终答案，附件题为 null
     * @param maxScore 该题满分
     */
    record Request(Long taskId, String questionKey, String kind, String title, Object answer, BigDecimal maxScore) {
    }

    /**
     * 判定结果
     *
     * @param ok      是否成功
     * @param score   得分（成功时有值）
     * @param comment 判定说明
     */
    record Result(boolean ok, BigDecimal score, String comment) {
        public static Result ok(BigDecimal score, String comment) {
            return new Result(true, score, comment);
        }

        public static Result fail(String comment) {
            return new Result(false, null, comment);
        }
    }

    Result score(Request request);
}
