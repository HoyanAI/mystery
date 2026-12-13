package org.dromara.web.util;

import cn.hutool.crypto.digest.HMac;
import cn.hutool.crypto.digest.HmacAlgorithm;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.redis.utils.RedisUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 社会化/SSO 登录 state 签发与校验工具。
 *
 * <p>State 通过 HMAC-SHA256 签名，防止篡改；同时使用 Redis 中的 nonce 做单次使用校验，防重放。</p>
 *
 * @author SparkOne
 */
@Component
@RequiredArgsConstructor
public class SocialAuthStateHolder {

    /**
     * State 解析后的载荷。
     */
    public record StatePayload(String tenantCode, String platform, String nonce, long timestamp) {
    }

    private static final String NONCE_KEY_PREFIX = "sso:nonce:";
    private static final long NONCE_TTL_SECONDS = 300;

    /** 配置项名称 */
    public static final String PROPERTY = "sparkone.social.state-secret";

    /** 对应的环境变量名 */
    public static final String ENV_NAME = "SOCIAL_STATE_SECRET";

    /** 最小长度 */
    public static final int MIN_LENGTH = 32;

    /** 历史占位默认值，禁止使用 */
    static final String PLACEHOLDER = "change-me-please";

    @Value("${" + PROPERTY + ":}")
    private String secret;

    /**
     * 启动校验。该 Bean 始终存在（SSO 接口常驻，没有"社交登录是否启用"的开关），因此始终校验。
     */
    @PostConstruct
    void validateOnStartup() {
        validate(secret);
    }

    /**
     * 校验签名密钥，不合法时抛出 {@link IllegalStateException}。
     */
    static void validate(String secret) {
        String hint = " 请设置环境变量 " + ENV_NAME + "（配置项 " + PROPERTY + "），"
            + "可用 `openssl rand -base64 48` 生成。";
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("社交登录 state 签名密钥未配置。" + hint);
        }
        if (PLACEHOLDER.equals(secret)) {
            throw new IllegalStateException("社交登录 state 签名密钥不能使用占位默认值。" + hint);
        }
        if (secret.length() < MIN_LENGTH) {
            throw new IllegalStateException("社交登录 state 签名密钥长度不足 " + MIN_LENGTH + " 个字符。" + hint);
        }
    }

    /**
     * nonce 存取抽象：默认使用 {@link RedisUtils}，测试可注入 in-memory 实现。
     */
    private BiConsumer<String, Duration> nonceSetter =
        (key, ttl) -> RedisUtils.setCacheObject(key, "1", ttl);
    private Function<String, Boolean> nonceConsumer = RedisUtils::deleteObject;

    /**
     * 测试专用：替换 nonce 存取器，避免依赖 Spring 容器初始化的静态工具类。
     */
    void setNonceStore(BiConsumer<String, Duration> setter, Function<String, Boolean> consumer) {
        this.nonceSetter = setter;
        this.nonceConsumer = consumer;
    }

    /**
     * 签发 state，内部生成 nonce 并落库 Redis（TTL 5 分钟）。
     *
     * @param tenantCode 租户短代码
     * @param platform   平台 dingtalk / wecom / feishu
     * @return URL-safe base64 字符串
     */
    public String sign(String tenantCode, String platform) {
        String nonce = UUID.randomUUID().toString().replace("-", "");
        long ts = System.currentTimeMillis();
        String payload = buildPayload(tenantCode, platform, nonce, ts);
        String mac = hmacSha256Hex(payload);
        // 记录 nonce 供单次使用
        nonceSetter.accept(NONCE_KEY_PREFIX + nonce, Duration.ofSeconds(NONCE_TTL_SECONDS));
        String token = payload + "|" + mac;
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(token.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 校验 state，校验通过则消费 nonce；重复校验会抛异常。
     *
     * @param stateBase64 {@link #sign(String, String)} 返回值
     * @return state 载荷
     */
    public StatePayload verify(String stateBase64) {
        if (StringUtils.isBlank(stateBase64)) {
            throw new ServiceException("state 参数缺失");
        }
        String token;
        try {
            token = new String(Base64.getUrlDecoder().decode(stateBase64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ServiceException("state 格式错误");
        }
        String[] parts = token.split("\\|");
        if (parts.length != 5) {
            throw new ServiceException("state 载荷异常");
        }
        String tenantCode = parts[0];
        String platform = parts[1];
        String nonce = parts[2];
        long ts;
        try {
            ts = Long.parseLong(parts[3]);
        } catch (NumberFormatException e) {
            throw new ServiceException("state 时间戳异常");
        }
        String givenMac = parts[4];
        String payload = buildPayload(tenantCode, platform, nonce, ts);
        String expectedMac = hmacSha256Hex(payload);
        if (!MessageDigest.isEqual(expectedMac.getBytes(StandardCharsets.UTF_8),
            givenMac.getBytes(StandardCharsets.UTF_8))) {
            throw new ServiceException("state 签名验证失败");
        }
        if (System.currentTimeMillis() - ts > NONCE_TTL_SECONDS * 1000L) {
            throw new ServiceException("state 已过期");
        }
        // 单次使用：nonce 不存在或删除失败视为已消费
        Boolean consumed = nonceConsumer.apply(NONCE_KEY_PREFIX + nonce);
        if (consumed == null || !consumed) {
            throw new ServiceException("state 已被使用或已过期");
        }
        return new StatePayload(tenantCode, platform, nonce, ts);
    }

    private static String buildPayload(String tenantCode, String platform, String nonce, long ts) {
        return tenantCode + "|" + platform + "|" + nonce + "|" + ts;
    }

    private String hmacSha256Hex(String data) {
        HMac mac = new HMac(HmacAlgorithm.HmacSHA256, secret.getBytes(StandardCharsets.UTF_8));
        return mac.digestHex(data);
    }
}
