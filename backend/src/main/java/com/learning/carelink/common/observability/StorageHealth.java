package com.learning.carelink.common.observability;

import com.learning.carelink.storage.application.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("storage") @RequiredArgsConstructor
public class StorageHealth implements HealthIndicator {
    private final StorageService storage;
    @Override public Health health() {
        try {return storage.healthy()?Health.up().build():Health.down().build();}
        catch(RuntimeException ex){return Health.down().build();}
    }
}
