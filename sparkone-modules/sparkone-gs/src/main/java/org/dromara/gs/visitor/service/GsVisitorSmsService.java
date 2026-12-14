package org.dromara.gs.visitor.service;

import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.constant.Constants;
import org.dromara.common.core.constant.GlobalConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.redis.utils.RedisUtils;
import org.dromara.sms4j.api.SmsBlend;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RateType;
import org.dromara.sms4j.api.entity.SmsResponse;
import org.dromara.sms4j.core.factory.SmsFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;

/**
 * 访问员短信验证码。
 * <p>
 * 验证码的 Redis 键带 {@code visitor:场景:} 前缀，与后台用户的短信验证码分开（06 方案 C8：
 * 后台用户的验证码键只按手机号，同一手机号的员工和访问员会互相覆盖）。
 * <p>
 * 发送方式：{@code gs.visitor.sms.enabled=true} 时用 sms4j 真实发送；关闭时只有配置了
 * {@code gs.visitor.sms.mock-code}（仅开发、测试环境）才使用固定验证码；两者都没有则拒绝发送，不静默降级。
 *
 * @author jin
 */
@Slf4j
@Service
public class GsVisitorSmsService {

    /** 是否真实发送短信 */
    @Value("${gs.visitor.sms.enabled:false}")
    private boolean enabled;

    /** sms4j 的配置名 */
    @Value("${gs.visitor.sms.config-name:config1}")
    private String configName;

    /** 短信模板编号 */
    @Value("${gs.visitor.sms.template-id:}")
    private String templateId;

    /** 同一 IP 每小时最多发送次数 */
    @Value("${gs.visitor.sms.ip-limit-per-hour:20}")
    private int ipLimitPerHour;

    /** 同一验证码最多允许错几次，达到后作废 */
    static final int MAX_FAILURES = 5;

    /** 开发、测试环境的固定验证码；生产环境不得配置 */
    @Value("${gs.visitor.sms.mock-code:}")
    private String mockCode;

    /**
     * 发送验证码
     *
     * @param mobile 手机号
     * @param scene  场景：login、register
     * @param ip     请求方 IP，用于按 IP 限流（接口上的注解只按手机号限流，换号码就能刷）
     */
    public void send(String mobile, String scene, String ip) {
        // 键里带上限值：Redisson 的 trySetRate 只在限流器首次创建时设置速率，
        // 不带的话调整 gs.visitor.sms.ip-limit-per-hour 后，已存在的限流器仍按旧值执行
        if (RedisUtils.rateLimiter(GlobalConstants.GLOBAL_REDIS_KEY + "gs_visitor_sms_ip:" + ipLimitPerHour + ":" + ip,
            RateType.OVERALL, ipLimitPerHour, 3600) == -1) {
            throw new ServiceException("发送过于频繁，请稍后再试");
        }
        String code;
        if (enabled) {
            code = randomCode();
            LinkedHashMap<String, String> params = new LinkedHashMap<>(1);
            params.put("code", code);
            SmsBlend smsBlend = SmsFactory.getSmsBlend(configName);
            SmsResponse response = smsBlend.sendMessage(mobile, templateId, params);
            if (!response.isSuccess()) {
                log.error("访问员验证码短信发送失败：{}", response);
                throw new ServiceException("短信发送失败，请稍后再试");
            }
        } else if (StringUtils.isNotBlank(mockCode)) {
            code = mockCode;
            log.info("短信服务未启用，使用固定验证码（仅限开发、测试环境）：scene={}", scene);
        } else {
            throw new ServiceException("短信服务未配置，暂时不能发送验证码");
        }
        RedisUtils.setCacheObject(key(mobile, scene), code, Duration.ofMinutes(Constants.CAPTCHA_EXPIRATION));
    }

    /**
     * 校验验证码。成功后作废，不能重复使用；错误达到 {@value #MAX_FAILURES} 次也作废，防止猜码。
     * 取值和删除是原子的：并发提交同一个验证码只有一个能通过
     *
     * @return 是否正确
     */
    public boolean verify(String mobile, String scene, String code) {
        if (StringUtils.isBlank(code)) {
            return false;
        }
        String key = key(mobile, scene);
        RBucket<String> bucket = RedisUtils.getClient().getBucket(key);
        String expected = bucket.get();
        if (expected == null) {
            return false;
        }
        if (expected.equals(code)) {
            // 匹配才删除，原子操作
            boolean consumed = bucket.compareAndSet(expected, null);
            if (consumed) {
                RedisUtils.deleteObject(key + ":fail");
            }
            return consumed;
        }
        RAtomicLong failures = RedisUtils.getClient().getAtomicLong(key + ":fail");
        long count = failures.incrementAndGet();
        failures.expire(Duration.ofMinutes(Constants.CAPTCHA_EXPIRATION));
        if (count >= MAX_FAILURES) {
            RedisUtils.deleteObject(key);
            RedisUtils.deleteObject(key + ":fail");
        }
        return false;
    }

    static String key(String mobile, String scene) {
        return GlobalConstants.CAPTCHA_CODE_KEY + "visitor:" + scene + ":" + mobile;
    }

    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();

    /** 6 位数字验证码，使用密码学安全随机数 */
    static String randomCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }
}
