package org.dromara.common.satoken.core.validator;

import org.springframework.beans.factory.InitializingBean;

/**
 * Sa-Token JWT 签名密钥启动校验
 * <p>
 * 密钥为空、过短或仍是公开的默认值时拒绝启动，避免 token 可被任何人伪造。
 */
public class JwtSecretKeyValidator implements InitializingBean {

    /** 配置项名称 */
    public static final String PROPERTY = "sa-token.jwt-secret-key";

    /** 对应的环境变量名 */
    public static final String ENV_NAME = "SA_TOKEN_JWT_SECRET";

    /** 最小长度 */
    public static final int MIN_LENGTH = 32;

    /** 公开的历史默认值，禁止使用 */
    static final String PUBLIC_DEFAULT = "abcdefghijklmnopqrstuvwxyz";

    private final String secret;

    public JwtSecretKeyValidator(String secret) {
        this.secret = secret;
    }

    @Override
    public void afterPropertiesSet() {
        validate(secret);
    }

    /**
     * 校验密钥，不合法时抛出 {@link IllegalStateException}
     */
    public static void validate(String secret) {
        String hint = " 请设置环境变量 " + ENV_NAME + "（配置项 " + PROPERTY + "），"
            + "可用 `openssl rand -base64 48` 生成。";
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT 签名密钥未配置。" + hint);
        }
        if (PUBLIC_DEFAULT.equals(secret)) {
            throw new IllegalStateException("JWT 签名密钥不能使用公开的默认值。" + hint);
        }
        if (secret.length() < MIN_LENGTH) {
            throw new IllegalStateException("JWT 签名密钥长度不足 " + MIN_LENGTH + " 个字符。" + hint);
        }
    }
}
