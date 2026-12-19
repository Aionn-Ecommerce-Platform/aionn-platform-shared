package com.aionn.platform.infrastructure.scheduling;

import net.javacrumbs.shedlock.core.ExtensibleLockProvider;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import net.javacrumbs.shedlock.support.KeepAliveLockProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

@Configuration(proxyBeanMethods = false)
@EnableSchedulerLock(defaultLockAtMostFor = "PT30M")
public class DistributedSchedulerLockConfiguration {

    @Bean(destroyMethod = "shutdown")
    ScheduledExecutorService schedulerLockExtensionExecutor() {
        return Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "shedlock-extension-");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Bean
    LockProvider schedulerLockProvider(
            DataSource dataSource,
            @Qualifier("schedulerLockExtensionExecutor") ScheduledExecutorService schedulerLockExtensionExecutor) {
        ExtensibleLockProvider jdbcProvider = new JdbcTemplateLockProvider(
                JdbcTemplateLockProvider.Configuration.builder()
                        .withJdbcTemplate(new JdbcTemplate(dataSource))
                        .usingDbTime()
                        .build());
        return new KeepAliveLockProvider(jdbcProvider, schedulerLockExtensionExecutor);
    }
}
