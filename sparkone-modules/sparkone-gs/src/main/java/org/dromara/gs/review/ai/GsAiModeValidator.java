package org.dromara.gs.review.ai;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * 启动校验：模拟 AI（{@code gs.ai.mode=mock}）只允许在 dev profile 使用，其他环境启动即失败，
 * 避免生产误配后用模拟分数放行
 *
 * @author jin
 */
@Component
public class GsAiModeValidator {

    private final Environment environment;
    private final String mode;

    public GsAiModeValidator(Environment environment, @Value("${gs.ai.mode:off}") String mode) {
        this.environment = environment;
        this.mode = mode;
    }

    @PostConstruct
    void check() {
        validate(mode, environment.acceptsProfiles(Profiles.of("dev")));
    }

    static void validate(String mode, boolean dev) {
        String m = mode == null ? GsAiDispatchService.MODE_OFF : mode.trim().toLowerCase();
        if (!GsAiDispatchService.MODE_OFF.equals(m) && !GsAiDispatchService.MODE_MOCK.equals(m)) {
            throw new IllegalStateException("gs.ai.mode 只能是 off 或 mock，当前为：" + mode);
        }
        if (GsAiDispatchService.MODE_MOCK.equals(m) && !dev) {
            throw new IllegalStateException("gs.ai.mode=mock 只允许在 dev profile 使用，其他环境请设为 off（环境变量 GS_AI_MODE）");
        }
    }
}
