package org.dromara.system.job;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 全局开启 Spring 定时任务调度。
 *
 * <p>{@link TenantSsoSyncJob} 等 {@code @Scheduled} 任务依赖它生效。</p>
 *
 * @author SparkOne
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
