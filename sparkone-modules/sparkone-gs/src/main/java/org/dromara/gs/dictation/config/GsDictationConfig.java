package org.dromara.gs.dictation.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 口述转写专用线程池：有界队列，满了拒绝（被拒绝的记录保持 transcribing，由重试定时任务接手，不在请求线程里同步执行）
 *
 * @author jin
 */
@Configuration
public class GsDictationConfig {

    public static final String EXECUTOR = "gsDictationExecutor";

    @Bean(name = EXECUTOR)
    public ThreadPoolTaskExecutor gsDictationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("gs-dictation-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setKeepAliveSeconds(60);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}
