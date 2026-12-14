package org.dromara.gs.dictation.service;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * 启动校验：模拟语音服务（{@code gs.speech.mode=mock}）只允许在 dev profile 使用，其他环境启动即失败
 *
 * @author jin
 */
@Component
public class GsSpeechModeValidator {

    private final Environment environment;
    private final String mode;

    public GsSpeechModeValidator(Environment environment, @Value("${gs.speech.mode:off}") String mode) {
        this.environment = environment;
        this.mode = mode;
    }

    @PostConstruct
    void check() {
        validate(mode, environment.acceptsProfiles(Profiles.of("dev")));
    }

    static void validate(String mode, boolean dev) {
        String m = mode == null ? GsSpeechService.MODE_OFF : mode.trim().toLowerCase();
        if (!GsSpeechService.MODE_OFF.equals(m) && !GsSpeechService.MODE_MOCK.equals(m)) {
            throw new IllegalStateException("gs.speech.mode 只能是 off 或 mock，当前为：" + mode);
        }
        if (GsSpeechService.MODE_MOCK.equals(m) && !dev) {
            throw new IllegalStateException("gs.speech.mode=mock 只允许在 dev profile 使用，其他环境请设为 off（环境变量 GS_SPEECH_MODE）");
        }
    }
}
