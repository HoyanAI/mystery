package org.dromara.gs.dictation.service;

/**
 * 语音转写与口述整理服务接口。真实实现接入外部服务后替换；开发期用 {@link GsMockSpeechService}。
 * 实现遇到明确失败返回 {@link Result#fail}，网络异常等可重试的问题抛运行时异常（由重试机制接手）
 *
 * @author jin
 */
public interface GsSpeechService {

    /** 模式：不启用（生产默认） */
    String MODE_OFF = "off";
    /** 模式：模拟实现（仅 dev profile） */
    String MODE_MOCK = "mock";

    /**
     * 待转写的录音
     *
     * @param dictationId 口述编号
     * @param store       存储类型
     * @param objectKey   对象键
     * @param contentType 内容类型
     * @param durationSec 客户端上报时长（秒）
     */
    record Audio(Long dictationId, String store, String objectKey, String contentType, int durationSec) {
    }

    /**
     * 结果
     *
     * @param ok    是否成功
     * @param text  成功时的文本
     * @param error 失败说明
     */
    record Result(boolean ok, String text, String error) {
        public static Result ok(String text) {
            return new Result(true, text, null);
        }

        public static Result fail(String error) {
            return new Result(false, null, error);
        }
    }

    /** 转写：返回原文 */
    Result transcribe(Audio audio);

    /** 整理：把口语原文整理成书面答案 */
    Result organize(String transcript, String questionTitle);
}
