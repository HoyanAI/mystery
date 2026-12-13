package org.dromara.web.util;

import org.dromara.common.core.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link SocialAuthStateHolder} 单元测试。
 *
 * <p>通过注入 in-memory nonce 存储避免加载 Spring-backed {@code RedisUtils}。</p>
 *
 * @author SparkOne
 */
@Tag("dev")
@DisplayName("社会化登录 State 签发/校验单元测试")
class SocialAuthStateHolderTest {

    private SocialAuthStateHolder holder;
    private Map<String, Duration> store;

    @BeforeEach
    void setUp() {
        holder = new SocialAuthStateHolder();
        ReflectionTestUtils.setField(holder, "secret", "test-secret-please-change");
        store = new HashMap<>();
        holder.setNonceStore(
            (key, ttl) -> store.put(key, ttl),
            key -> store.remove(key) != null
        );
    }

    @DisplayName("sign 后 verify 成功返回相同的 tenantCode/platform")
    @Test
    void sign_thenVerify_succeeds() {
        String state = holder.sign("acme", "dingtalk");
        SocialAuthStateHolder.StatePayload payload = holder.verify(state);

        assertThat(payload.tenantCode()).isEqualTo("acme");
        assertThat(payload.platform()).isEqualTo("dingtalk");
        assertThat(payload.nonce()).isNotBlank();
        assertThat(payload.timestamp()).isLessThanOrEqualTo(System.currentTimeMillis());
    }

    @DisplayName("verify - 被篡改的签名抛 ServiceException，nonce 不被消费")
    @Test
    void verify_withTamperedSignature_throws() {
        String state = holder.sign("acme", "dingtalk");
        int storeSizeBefore = store.size();

        // 翻转中间一位（避开 base64 unpadded 末尾的未使用 bit）
        char[] chars = state.toCharArray();
        int mid = chars.length / 2;
        chars[mid] = chars[mid] == 'A' ? 'B' : 'A';
        String tampered = new String(chars);

        assertThatThrownBy(() -> holder.verify(tampered))
            .isInstanceOf(ServiceException.class)
            .hasMessageContaining("签名");
        // nonce 不应被消费（签名失败路径先抛异常）
        assertThat(store).hasSize(storeSizeBefore);
    }

    @DisplayName("verify - 重用同一 state 抛 '已被使用或已过期'")
    @Test
    void verify_withReusedState_throws() {
        String state = holder.sign("acme", "wecom");
        // 首次校验成功
        SocialAuthStateHolder.StatePayload first = holder.verify(state);
        assertThat(first.platform()).isEqualTo("wecom");

        // 再次使用同一 state —— nonce 已被消费
        assertThatThrownBy(() -> holder.verify(state))
            .isInstanceOf(ServiceException.class)
            .hasMessageContaining("已被使用或已过期");
    }

    @DisplayName("verify - 空字符串抛 'state 参数缺失'")
    @Test
    void verify_withBlankState_throws() {
        assertThatThrownBy(() -> holder.verify(""))
            .isInstanceOf(ServiceException.class)
            .hasMessageContaining("state 参数缺失");
    }

    @DisplayName("verify - 非法格式 base64 抛格式异常")
    @Test
    void verify_withInvalidBase64_throws() {
        assertThatThrownBy(() -> holder.verify("!!!not-base64!!!"))
            .isInstanceOf(ServiceException.class)
            .hasMessageContaining("格式");
    }

    @DisplayName("verify - 载荷段数不匹配抛异常")
    @Test
    void verify_withWrongPartCount_throws() {
        String fake = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("a|b|c".getBytes());
        assertThatThrownBy(() -> holder.verify(fake))
            .isInstanceOf(ServiceException.class)
            .hasMessageContaining("state 载荷异常");
    }
}
