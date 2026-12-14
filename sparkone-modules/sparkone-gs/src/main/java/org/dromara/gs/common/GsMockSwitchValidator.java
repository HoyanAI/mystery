package org.dromara.gs.common;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * 启动校验：模拟验证码、模拟邮件、本地文件存储只允许在 dev profile 使用，其他环境启动即失败
 *
 * @author jin
 */
@Component
public class GsMockSwitchValidator {

    private final Environment environment;
    private final String smsMockCode;
    private final boolean mailMock;
    private final String storageMode;

    public GsMockSwitchValidator(Environment environment,
                                 @Value("${gs.visitor.sms.mock-code:}") String smsMockCode,
                                 @Value("${gs.mail.mock:false}") boolean mailMock,
                                 @Value("${gs.storage.mode:s3}") String storageMode) {
        this.environment = environment;
        this.smsMockCode = smsMockCode;
        this.mailMock = mailMock;
        this.storageMode = storageMode;
    }

    @PostConstruct
    void check() {
        validate(smsMockCode, mailMock, storageMode, environment.acceptsProfiles(Profiles.of("dev")));
    }

    static void validate(String smsMockCode, boolean mailMock, String storageMode, boolean dev) {
        if (dev) {
            return;
        }
        if (smsMockCode != null && !smsMockCode.isBlank()) {
            throw new IllegalStateException("gs.visitor.sms.mock-code 只允许在 dev profile 使用，其他环境必须留空，否则任何人都能用固定验证码登录访问员账号");
        }
        if (mailMock) {
            throw new IllegalStateException("gs.mail.mock=true 只允许在 dev profile 使用，其他环境必须为 false，否则邮件只写记录不真正发送");
        }
        if (storageMode != null && "local".equalsIgnoreCase(storageMode.trim())) {
            throw new IllegalStateException("gs.storage.mode=local 只允许在 dev profile 使用，其他环境请设为 s3（环境变量 GS_STORAGE_MODE），否则附件落在本机磁盘");
        }
    }
}
