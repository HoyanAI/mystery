package org.dromara.system.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.system.service.ITenantSsoSyncService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 租户 SSO 通讯录同步定时任务（Spring 调度）。
 *
 * <p>开关 {@code sparkone.sso-sync.enabled}（默认 false），执行时间 {@code sparkone.sso-sync.cron}
 * （默认每天 02:00）。调度由 {@link SchedulingConfig} 上的 {@code @EnableScheduling} 全局开启。</p>
 *
 * <p>多实例部署时，各实例会在同一时刻触发：用一把租约 10 分钟、执行完也不主动释放的锁去重，
 * 保证同一个触发时刻只有一个实例执行。单个租户的并发保护由同步服务内部的锁负责。</p>
 *
 * @author SparkOne
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sparkone.sso-sync", name = "enabled", havingValue = "true")
public class TenantSsoSyncJob {

    private static final String LOCK_KEY = "tenant:sso-sync:job:lock";

    private final ITenantSsoConfigService configService;
    private final ITenantSsoSyncService syncService;
    private final RedissonClient redissonClient;

    @Scheduled(cron = "${sparkone.sso-sync.cron:0 0 2 * * ?}")
    public void execute() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean acquired;
        try {
            acquired = lock.tryLock(0, 10, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!acquired) {
            log.info("[tenantSsoSyncJob] 其他实例正在执行或刚执行过，本次跳过");
            return;
        }
        List<SysTenantSsoConfigVo> all = configService.listAllSyncEnabled();
        int ok = 0;
        int fail = 0;
        for (SysTenantSsoConfigVo cfg : all) {
            try {
                syncService.sync(cfg.getTenantId(), cfg.getPlatform(), "AUTO");
                ok++;
            } catch (Exception e) {
                fail++;
                log.error("[tenantSsoSyncJob] sync failed tenant={} platform={}",
                    cfg.getTenantId(), cfg.getPlatform(), e);
            }
        }
        log.info("[tenantSsoSyncJob] done total={} ok={} fail={}", all.size(), ok, fail);
    }
}
