package org.dromara.gs.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.gs.appeal.service.GsAppealAutoCloseService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 申诉自动结案：每小时把裁定后超过 7 天仍未确认（已驳回、已改分）的工单关闭。
 * 开关与多实例去重同 {@link GsInvitationJob}
 *
 * @author jin
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "gs.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GsAppealAutoCloseJob {

    private static final String LOCK_KEY = "gs:job:appeal-auto-close:lock";
    public static final int STALE_DAYS = 7;

    private final GsAppealAutoCloseService autoCloseService;
    private final RedissonClient redissonClient;

    @Scheduled(cron = "0 0 * * * ?")
    public void execute() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean acquired;
        try {
            acquired = lock.tryLock(0, 30, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!acquired) {
            log.info("[gsAppealAutoCloseJob] 其他实例正在执行或刚执行过，本次跳过");
            return;
        }
        try {
            log.info("[gsAppealAutoCloseJob] closed={}", autoCloseService.closeStale(STALE_DAYS));
        } catch (Exception e) {
            log.error("[gsAppealAutoCloseJob] 执行失败", e);
        }
    }
}
