package org.dromara.gs.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.gs.attachment.service.GsRetentionCleanupService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 附件保存期限清理：每天凌晨 3 点清理超过保存期限的附件与口述录音。开关与多实例去重同 {@link GsInvitationJob}
 *
 * @author jin
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "gs.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GsRetentionCleanupJob {

    private static final String LOCK_KEY = "gs:job:retention-cleanup:lock";

    private final GsRetentionCleanupService cleanupService;
    private final RedissonClient redissonClient;

    @Scheduled(cron = "0 0 3 * * ?")
    public void execute() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean acquired;
        try {
            acquired = lock.tryLock(0, 60, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!acquired) {
            log.info("[gsRetentionCleanupJob] 其他实例正在执行或刚执行过，本次跳过");
            return;
        }
        try {
            int n = cleanupService.clearExpired();
            log.info("[gsRetentionCleanupJob] cleared={}", n);
        } catch (Exception e) {
            log.error("[gsRetentionCleanupJob] 执行失败", e);
        }
    }
}
