package com.learning.carelink.common.observability;

import com.learning.carelink.common.config.CarelinkProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component @RequiredArgsConstructor
public class MetricsAccess {
    private final CarelinkProperties properties;
    public boolean allowed(HttpServletRequest request) {
        String token=properties.observability().metricsToken();String header=request.getHeader("Authorization");
        return token!=null && !token.isBlank() && header!=null && header.startsWith("Bearer ")
            && MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),header.substring(7).getBytes(StandardCharsets.UTF_8));
    }
}
