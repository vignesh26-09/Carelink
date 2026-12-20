package com.learning.carelink.common.config;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

public class ExplicitProfileInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        String[] profiles = context.getEnvironment().getActiveProfiles();
        if (profiles.length != 1 || !java.util.List.of("local", "prod", "test").contains(profiles[0]))
            throw new IllegalStateException("Select an explicit Spring profile: local, prod or test");
    }
}
