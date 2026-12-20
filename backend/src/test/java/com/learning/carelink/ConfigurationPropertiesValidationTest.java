package com.learning.carelink;

import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.common.config.ExplicitProfileInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.GenericApplicationContext;
import java.util.Base64;
import static org.assertj.core.api.Assertions.*;

class ConfigurationPropertiesValidationTest {
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(CarelinkProperties.class)
    static class PropertiesConfiguration {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withPropertyValues("spring.profiles.active=test")
        .withUserConfiguration(PropertiesConfiguration.class);

    @Test void missingProfileFails() {
        try (var context = new GenericApplicationContext()) {
            assertThatThrownBy(() -> new ExplicitProfileInitializer().initialize(context))
                .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test void missingAndWeakJwtKeysFail() {
        runner.withPropertyValues("carelink.security.jwt.secret=")
            .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("carelink.security.jwt.secret=short")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test void weakDataKeyFails() {
        runner.withPropertyValues("carelink.security.data-key=short")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test void acceptsHexAndBase64() {
        String hex = "0123456789abcdef".repeat(4);
        String base64 = Base64.getEncoder().encodeToString(CarelinkProperties.decodeKey(hex));
        assertThat(CarelinkProperties.decodeKey(base64)).isEqualTo(CarelinkProperties.decodeKey(hex));
        runner.withPropertyValues("carelink.security.jwt.secret=" + base64)
            .run(context -> assertThat(context).hasNotFailed());
    }
}
