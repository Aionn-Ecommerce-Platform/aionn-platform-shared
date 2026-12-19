package com.aionn.platform.infrastructure.runtime;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

/** Common scheduler/async executors ported from the monolith app configuration. */
@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableAsync
@ConfigurationPropertiesScan("com.aionn")
public class ServiceRuntimeConfiguration {

    @Bean
    public ThreadPoolTaskScheduler taskScheduler(@Value("${spring.task.scheduling.pool.size:8}") int poolSize) {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(Math.max(2, poolSize));
        scheduler.setThreadNamePrefix("aionn-sched-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }

    @Bean(name = "taskExecutor")
    public ThreadPoolTaskExecutor taskExecutor() {
        ThreadPoolTaskExecutor executor = baseExecutor("aionn-async-", 8, 500);
        executor.setMaxPoolSize(16);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        return executor;
    }

    @Bean(name = "notificationTaskExecutor")
    public ThreadPoolTaskExecutor notificationTaskExecutor() {
        ThreadPoolTaskExecutor executor = baseExecutor("aionn-notify-", 4, 5000);
        executor.setMaxPoolSize(4);
        executor.setRejectedExecutionHandler(discardWhenSaturated("notificationTaskExecutor"));
        return executor;
    }

    @Bean(name = "searchIndexTaskExecutor")
    public ThreadPoolTaskExecutor searchIndexTaskExecutor() {
        ThreadPoolTaskExecutor executor = baseExecutor("aionn-search-", 1, 5000);
        executor.setMaxPoolSize(1);
        executor.setRejectedExecutionHandler(discardWhenSaturated("searchIndexTaskExecutor"));
        return executor;
    }

    private static ThreadPoolTaskExecutor baseExecutor(String prefix, int corePoolSize, int queueCapacity) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix(prefix);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }

    private static RejectedExecutionHandler discardWhenSaturated(String executorName) {
        return (task, executor) -> log.warn("{} is saturated (queue={}); dropping async trigger",
                executorName, executor.getQueue().size());
    }
}
