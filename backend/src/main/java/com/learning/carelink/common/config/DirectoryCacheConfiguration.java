package com.learning.carelink.common.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration @EnableCaching
public class DirectoryCacheConfiguration {
    @Bean CaffeineCacheManager cacheManager() {
        var manager=new CaffeineCacheManager("publicDoctors","publicDoctor","publicHospitals","publicHospital","legacyDoctors","legacyHospitals");
        manager.setCaffeine(Caffeine.newBuilder().maximumSize(512).expireAfterWrite(Duration.ofSeconds(60)).recordStats());
        manager.setAllowNullValues(false);return manager;
    }
}
