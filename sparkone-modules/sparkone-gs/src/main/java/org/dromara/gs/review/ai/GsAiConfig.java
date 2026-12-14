package org.dromara.gs.review.ai;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * AI 判定专用线程池：有界队列，满了拒绝（被拒绝的项保持 pending，由重试定时任务接手，不在请求线程里同步执行）
 *
 * @author jin
 */
@Configuration
public class GsAiConfig {

    public static final String EXECUTOR = "gsAiExecutor";

    @Bean(name = EXECUTOR)
    public ThreadPoolTaskExecutor gsAiExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("gs-ai-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setKeepAliveSeconds(60);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}
