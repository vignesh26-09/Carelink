package com.learning.carelink.common.security;

import com.learning.carelink.common.config.CarelinkProperties;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service @RequiredArgsConstructor
public class AuditRetention {
    private final CarelinkProperties properties;
    private final JdbcTemplate jdbc;
    @Scheduled(initialDelay=3600000,fixedDelay=3600000)
    @SchedulerLock(name="auditRetention",lockAtMostFor="PT10M")
    public void expire() {
        jdbc.update("DELETE FROM audit_log WHERE id IN (SELECT id FROM audit_log WHERE occurred_at<now()-make_interval(days=>?) ORDER BY occurred_at LIMIT 5000)",properties.audit().retentionDays());
    }
}
