package org.dromara.common.encrypt.properties;

import lombok.Data;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * api解密属性配置类
 * @author wdhcr
 */
@Data
@ConfigurationProperties(prefix = "api-decrypt")
public class ApiDecryptProperties implements InitializingBean {

    /**
     * 加密开关
     */
    private Boolean enabled;

    /**
     * 头部标识
     */
    private String headerFlag;

    /**
     * 响应加密公钥
     */
    private String publicKey;

    /**
     * 请求解密私钥
     */
    private String privateKey;

    @Override
    public void afterPropertiesSet() {
        validate(enabled, publicKey, privateKey);
    }

    /**
     * 启动校验：开启接口加密时公钥、私钥都不能为空，否则抛出 {@link IllegalStateException}。
     */
    static void validate(Boolean enabled, String publicKey, String privateKey) {
        if (!Boolean.TRUE.equals(enabled)) {
            return;
        }
        if (publicKey == null || publicKey.isBlank()) {
            throw new IllegalStateException("api-decrypt.enabled=true 但响应加密公钥未配置。"
                + "请设置环境变量 API_DECRYPT_PUBLIC_KEY（配置项 api-decrypt.public-key），或关闭 api-decrypt.enabled。");
        }
        if (privateKey == null || privateKey.isBlank()) {
            throw new IllegalStateException("api-decrypt.enabled=true 但请求解密私钥未配置。"
                + "请设置环境变量 API_DECRYPT_PRIVATE_KEY（配置项 api-decrypt.private-key），或关闭 api-decrypt.enabled。");
        }
    }

}
