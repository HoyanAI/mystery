package org.dromara.gs.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.gs.invitation.service.GsReminderService;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 任务提醒定时任务：每 10 分钟给待执行、执行中且到了提醒时长的任务承接人发邮件（同一计时周期只发一次）。
 * 开关与多实例去重同 {@link GsInvitationJob}
 *
 * @author jin
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "gs.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GsReminderJob {

    private static final String LOCK_KEY = "gs:job:task-reminder:lock";

    private final GsReminderService reminderService;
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
            log.info("[gsReminderJob] 其他实例正在执行或刚执行过，本次跳过");
            return;
        }
        try {
            int n = reminderService.remindDue();
            int exams = reminderService.remindExamDue();
            log.info("[gsReminderJob] reminded={}, exams={}", n, exams);
        } catch (Exception e) {
            log.error("[gsReminderJob] 执行失败", e);
        }
    }
}
