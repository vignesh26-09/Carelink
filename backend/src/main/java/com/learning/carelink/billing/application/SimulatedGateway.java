package com.learning.carelink.billing.application;

import com.learning.carelink.common.config.CarelinkProperties;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SimulatedGateway implements PaymentGateway {
    private final CarelinkProperties properties;
    private final Environment environment;
    private void requireEnabled() {
        if(!properties.payments().demoEnabled() || !properties.payments().provider().equals("simulated") || environment.acceptsProfiles(Profiles.of("prod")))
            throw new AccessDeniedException("Simulated payments are disabled.");
    }
    @Override public Result capture(String key,BigDecimal amount,String currency) {
        requireEnabled();return new Result("simulated","sim-pay-"+key);
    }
    @Override public Result refund(String key,String reference,BigDecimal amount,String currency) {
        requireEnabled();return new Result("simulated","sim-refund-"+key);
    }
}
