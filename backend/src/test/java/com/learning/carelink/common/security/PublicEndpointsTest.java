package com.learning.carelink.common.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;

class PublicEndpointsTest {
    @ParameterizedTest
    @CsvSource({
        "GET, /api/v1/hospitals",
        "GET, /api/v1/hospitals/11111111-1111-1111-1111-111111111111",
        "GET, /api/v1/doctors",
        "GET, /api/v1/doctors/22222222-2222-2222-2222-222222222222",
        "GET, /api/v1/public/impact",
        "GET, /api/hospitals",
        "GET, /api/doctors",
        "GET, /api/public/impact",
        "POST, /api/auth/login",
        "POST, /api/v1/auth/login",
        "POST, /api/v1/auth/register",
        "POST, /api/v1/auth/register-doctor",
        "POST, /api/v1/auth/verify-otp",
        "POST, /api/v1/auth/refresh",
        "POST, /api/v1/auth/logout",
        "POST, /api/v1/auth/mfa/verify",
        "POST, /api/v1/payments/razorpay/webhook"
    })
    void allowsDocumentedPublicEndpoints(String method, String path) {
        assertThat(PublicEndpoints.matches(method, path)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/auth/me",
        "GET, /api/v1/auth/sessions",
        "GET, /api/v1/admin/staff",
        "GET, /api/v1/platform/administrators",
        "GET, /api/v1/appointments",
        "GET, /api/v1/doctors/22222222-2222-2222-2222-222222222222/slots",
        "GET, /api/v1/patient/profile",
        "GET, /api/v1/notifications",
        "POST, /api/v1/appointments",
        "POST, /api/v1/staff/walk-in",
        "DELETE, /api/v1/doctors/22222222-2222-2222-2222-222222222222",
        "PUT, /api/v1/hospitals/11111111-1111-1111-1111-111111111111"
    })
    void protectsPrivateAndMutatingEndpoints(String method, String path) {
        assertThat(PublicEndpoints.matches(method, path)).isFalse();
    }

    @Test
    void doesNotExposeUnversionedDetailPathsByMistake() {
        assertThat(PublicEndpoints.matches("GET", "/api/doctors/123")).isFalse();
        assertThat(PublicEndpoints.matches("GET", "/api/hospitals/123")).isFalse();
    }
}
