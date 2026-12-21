package com.learning.carelink.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import org.springframework.util.unit.DataSize;
import java.net.URI;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@ConfigurationProperties("carelink")
@Validated
public record CarelinkProperties(
    @NotNull @Valid Security security, @NotNull @Valid Otp otp,
    @NotNull @Valid Booking booking, @NotNull @Valid Mail mail,
    @NotNull @Valid Payments payments, @NotNull @Valid Storage storage,
    @NotNull @Valid Notifications notifications, @NotNull @Valid Audit audit,
    @NotNull @Valid Observability observability,
    @NotNull @Valid Seed seed, @NotNull Migration migration) {

    public record Security(@NotNull @Valid Jwt jwt, @NotNull @Valid Cors cors,
        @NotBlank String dataKey, @NotNull @Valid Mfa mfa,
        @NotNull @Valid RateLimit rateLimit, @NotNull Google google) {
        public Security {
            if (decodeKey(dataKey).length != 32)
                throw new IllegalArgumentException("Data key must contain exactly 256 bits");
        }
        @Override public String toString() { return "Security[redacted]"; }
    }
    public record Jwt(@NotBlank String secret, @NotBlank String issuer,
        @NotBlank String audience, @NotNull Duration accessTtl, @NotNull Duration refreshTtl) {
        public Jwt {
            if (decodeKey(secret).length < 32)
                throw new IllegalArgumentException("JWT key must contain at least 256 bits");
        }
        @AssertTrue(message = "Token lifetimes must be positive")
        public boolean isLifetimeValid() {
            return accessTtl != null && refreshTtl != null && accessTtl.isPositive() && refreshTtl.isPositive();
        }
        @Override public String toString() { return "Jwt[redacted]"; }
    }
    public record Cors(@NotEmpty List<@NotBlank String> allowedOrigins) {
        @AssertTrue(message = "CORS origins must be explicit HTTP or HTTPS origins")
        public boolean isExplicit() {
            return allowedOrigins != null && allowedOrigins.stream().allMatch(value -> {
                try {
                    URI uri = URI.create(value);
                    return List.of("http", "https").contains(uri.getScheme())
                        && uri.getHost() != null && uri.getUserInfo() == null
                        && uri.getRawQuery() == null && uri.getRawFragment() == null
                        && uri.getPath().isEmpty();
                } catch (IllegalArgumentException ex) { return false; }
            });
        }
    }
    public record Google(String clientId, String clientSecret) {
        @Override public String toString() { return "Google[redacted]"; }
    }
    public record Mfa(@NotNull List<String> requiredRoles) {}
    public record RateLimit(@Positive int loginPerMinute, @Positive int otpRequestPerHour,
        @Positive int otpVerifyPer10Min, @Positive int resetPerHour) {}
    public record Otp(@Min(6) @Max(6) int length, @NotNull Duration ttl,
        @Positive int maxAttempts, @NotNull Duration resendCooldown) {}
    public record Booking(@Positive int maxPending, @Positive int cancellationWindowHours,
        @Positive int confirmSlaHours, @Positive int slotHoldMinutes,
        @Positive int defaultSlotMinutes, @Positive int horizonDays, @Positive int noShowGraceMinutes, @NotNull ZoneId defaultTimezone) {}
    public record Mail(boolean enabled, String from, @NotBlank String provider,
        String apiKey, @NotNull URI signInUrl) {
        @AssertTrue(message = "Application base URL must be an absolute HTTP or HTTPS URL")
        public boolean isSignInUrlValid() {
            return signInUrl != null && List.of("http", "https").contains(signInUrl.getScheme())
                && signInUrl.getHost() != null && signInUrl.getUserInfo() == null;
        }
        @Override public String toString() { return "Mail[redacted]"; }
    }
    public record Payments(@NotBlank String provider, boolean demoEnabled, @NotBlank String currency,
        @NotNull @DecimalMin("0") @DecimalMax("1") java.math.BigDecimal taxRate, String webhookSecret) {
        @Override public String toString() { return "Payments[redacted]"; }
    }
    public record Storage(@NotBlank String type, @NotBlank String path,
        @NotNull DataSize maxSize, @NotEmpty List<String> allowedTypes,
        String endpoint,String bucket,String accessKey,String secretKey) {
        @Override public String toString() { return "Storage[redacted]"; }
    }
    public record Notifications(@NotEmpty List<Integer> reminderHours, @Positive int outboxPollSeconds,
        @Positive int maxAttempts, boolean deliveryEnabled) {}
    public record Migration(boolean adoptLegacySchema) {}
    public record Audit(@Positive int retentionDays) {}
    public record Observability(String metricsToken) {
        public Observability {
            if(metricsToken!=null && !metricsToken.isBlank() && metricsToken.length()<32)
                throw new IllegalArgumentException("Metrics token must be at least 32 characters.");
        }
        @Override public String toString() { return "Observability[redacted]"; }
    }
    public record Seed(boolean enabled, String ownerAddress, boolean demoDoctors,
        String doctorPassword, String adminPassword, boolean resetPasswords) {
        @Override public String toString() { return "Seed[redacted]"; }
    }

    public static byte[] decodeKey(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("A cryptographic key is required");
        try {
            String key = value.strip();
            return key.matches("[0-9a-fA-F]+") && key.length() % 2 == 0
                ? HexFormat.of().parseHex(key) : Base64.getDecoder().decode(key);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Cryptographic key must be valid hex or Base64");
        }
    }
}
