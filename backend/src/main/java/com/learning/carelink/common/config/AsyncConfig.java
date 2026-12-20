package com.learning.carelink.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock(defaultLockAtMostFor="PT10M")
public class AsyncConfig {
    @org.springframework.context.annotation.Bean
    net.javacrumbs.shedlock.core.LockProvider lockProvider(org.springframework.jdbc.core.JdbcTemplate jdbc) {
        return new net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider(
                net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider.Configuration.builder()
                    .withJdbcTemplate(jdbc).usingDbTime().build());
    }

    @Bean
    ThreadPoolTaskExecutor accountEmailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(32);
        executor.setThreadNamePrefix("carelink-email-");
        return executor;
    }
}
