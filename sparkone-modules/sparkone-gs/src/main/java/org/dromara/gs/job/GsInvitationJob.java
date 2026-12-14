package org.dromara.gs.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.gs.invitation.service.GsInvitationExpireService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 邀请过期定时任务：每 10 分钟把已过期的邀请转为已过期。
 * 开关 {@code gs.job.enabled}（默认开）。多实例部署时用租约 5 分钟、执行完不主动释放的锁去重，
 * 同一触发时刻只有一个实例执行（租约短于调度周期，下一个周期可以重新获得）
 *
 * @author jin
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "gs.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GsInvitationJob {

    private static final String LOCK_KEY = "gs:job:invitation-expire:lock";

    private final GsInvitationExpireService expireService;
    private final RedissonClient redissonClient;

    @Scheduled(cron = "0 */10 * * * ?")
    public void execute() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean acquired;
        try {
            acquired = lock.tryLock(0, 5, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!acquired) {
            log.info("[gsInvitationJob] 其他实例正在执行或刚执行过，本次跳过");
            return;
        }
        try {
            int n = expireService.expireDue();
            log.info("[gsInvitationJob] expired={}", n);
        } catch (Exception e) {
            log.error("[gsInvitationJob] 执行失败", e);
        }
    }
}
