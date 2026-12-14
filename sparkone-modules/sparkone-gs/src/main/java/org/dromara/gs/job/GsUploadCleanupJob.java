package org.dromara.gs.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.gs.attachment.service.GsUploadCleanupService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 未完成上传清理：每小时放弃超过 72 小时仍在上传中的附件分片并标记已清除。
 * 开关与多实例去重同 {@link GsInvitationJob}
 *
 * @author jin
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "gs.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GsUploadCleanupJob {

    private static final String LOCK_KEY = "gs:job:upload-cleanup:lock";

    private final GsUploadCleanupService cleanupService;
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
            log.info("[gsUploadCleanupJob] 其他实例正在执行或刚执行过，本次跳过");
            return;
        }
        try {
            int n = cleanupService.clearStale();
            log.info("[gsUploadCleanupJob] cleared={}", n);
        } catch (Exception e) {
            log.error("[gsUploadCleanupJob] 执行失败", e);
        }
    }
}
