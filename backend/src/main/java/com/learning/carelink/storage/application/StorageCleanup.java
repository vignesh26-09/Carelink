package com.learning.carelink.storage.application;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service @RequiredArgsConstructor
public class StorageCleanup {
    private final StorageService storage;
    private final JdbcTemplate jdbc;
    @Scheduled(initialDelay=3600000,fixedDelay=3600000)
    @SchedulerLock(name="storageOrphanCleanup",lockAtMostFor="PT30M")
    public void clean() {
        for(String key:storage.olderThan(Instant.now().minusSeconds(86400))) {
            if(Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM documents WHERE storage_key=? OR thumbnail_key=?)",Boolean.class,key,key))) storage.delete(key);
        }
    }
}
