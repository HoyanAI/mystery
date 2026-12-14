package org.dromara.gs.dictation.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * 模拟语音服务：转写为“（模拟转写）时长约 N 秒的口述内容”，整理为“【整理】”加去掉口头语的原文；
 * 模拟状态为失败时一律失败。状态只在 {@code gs.speech.mode=mock} 时有意义，开发环境可通过接口切换
 *
 * @author jin
 */
@Component
public class GsMockSpeechService implements GsSpeechService {

    /** 常见口头语 */
    private static final Pattern FILLERS = Pattern.compile("嗯+|啊+|呃+|哦+|那个|这个|就是说|就是|然后");

    private final AtomicBoolean failing = new AtomicBoolean(false);

    public void setFailing(boolean failing) {
        this.failing.set(failing);
    }

    public boolean isFailing() {
        return failing.get();
    }

    @Override
    public Result transcribe(Audio audio) {
        if (failing.get()) {
            return Result.fail("模拟转写失败");
        }
        return Result.ok(mockTranscript(audio.durationSec()));
    }

    @Override
    public Result organize(String transcript, String questionTitle) {
        if (failing.get()) {
            return Result.fail("模拟整理失败");
        }
        return Result.ok(mockOrganize(transcript));
    }

    static String mockTranscript(int durationSec) {
        return "（模拟转写）时长约 " + durationSec + " 秒的口述内容";
    }

    static String mockOrganize(String transcript) {
        String text = FILLERS.matcher(transcript == null ? "" : transcript).replaceAll("");
        return "【整理】" + text.trim();
    }
}
