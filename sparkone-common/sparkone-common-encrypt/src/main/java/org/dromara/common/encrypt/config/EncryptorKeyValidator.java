package org.dromara.common.encrypt.config;

import org.dromara.common.encrypt.enumd.AlgorithmType;
import org.dromara.common.encrypt.properties.EncryptorProperties;
import org.springframework.beans.factory.InitializingBean;

import java.nio.charset.StandardCharsets;

/**
 * 字段加密密钥启动校验
 * <p>
 * 开启 {@code mybatis-encryptor} 后，密钥缺失或长度不对时拒绝启动。
 * 否则应用能正常启动，直到第一次写入 {@code @EncryptField} 字段时才报错，
 * 或者因为算法是 BASE64 而把敏感字段只做了编码、等同明文入库。
 */
public class EncryptorKeyValidator implements InitializingBean {

    /** 对应的环境变量名 */
    public static final String ENV_NAME = "MYBATIS_ENCRYPT_PASSWORD";

    private final EncryptorProperties properties;

    public EncryptorKeyValidator(EncryptorProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        validate(properties.getAlgorithm(), properties.getPassword());
    }

    /**
     * 校验算法与密钥，不合法时抛出 {@link IllegalStateException}
     */
    public static void validate(AlgorithmType algorithm, String password) {
        String hint = " 请设置环境变量 " + ENV_NAME + "（配置项 mybatis-encryptor.password），"
            + "可用 `openssl rand -hex 16` 生成 32 位密钥。更换密钥后已加密的数据将无法解密。";
        if (algorithm == null || algorithm == AlgorithmType.DEFAULT || algorithm == AlgorithmType.BASE64) {
            throw new IllegalStateException("字段加密算法必须是 AES 或 SM4，BASE64 只是编码，不是加密。当前：" + algorithm);
        }
        if (algorithm != AlgorithmType.AES && algorithm != AlgorithmType.SM4) {
            // RSA、SM2 使用公私钥，不校验对称密钥
            return;
        }
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("字段加密密钥未配置。" + hint);
        }
        int length = password.getBytes(StandardCharsets.UTF_8).length;
        if (algorithm == AlgorithmType.AES && length != 16 && length != 24 && length != 32) {
            throw new IllegalStateException("AES 字段加密密钥长度必须是 16、24 或 32 字节，当前 " + length + "。" + hint);
        }
        if (algorithm == AlgorithmType.SM4 && length != 16) {
            throw new IllegalStateException("SM4 字段加密密钥长度必须是 16 字节，当前 " + length + "。" + hint);
        }
    }
}
