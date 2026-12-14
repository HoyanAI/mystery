package org.dromara.gs.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.gs.review.ai.GsAiDispatchService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * AI 判定重试：每 5 分钟重试超过 10 分钟仍为 pending 的项，尝试用尽记为 failed 转 CK。
 * 开关与多实例去重同 {@link GsInvitationJob}
 *
 * @author jin
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "gs.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GsAiRetryJob {

    private static final String LOCK_KEY = "gs:job:ai-retry:lock";
    public static final Duration STALE_AFTER = Duration.ofMinutes(10);

    private final GsAiDispatchService aiDispatchService;
    private final RedissonClient redissonClient;

    @Scheduled(cron = "0 */5 * * * ?")
    public void execute() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean acquired;
        try {
            acquired = lock.tryLock(0, 4, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!acquired) {
            log.info("[gsAiRetryJob] 其他实例正在执行或刚执行过，本次跳过");
            return;
        }
        try {
            int n = aiDispatchService.retryStale(STALE_AFTER);
            log.info("[gsAiRetryJob] retried={}", n);
        } catch (Exception e) {
            log.error("[gsAiRetryJob] 执行失败", e);
        }
    }
}
