package com.learning.carelink.common.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;

public final class PublicEndpoints {
    private PublicEndpoints() {}
    private static final Set<String> POSTS = Set.of("/api/auth/login","/api/auth/register","/api/auth/register-doctor",
            "/api/auth/verify-otp","/api/auth/resend-otp","/api/auth/google/exchange","/api/auth/google/complete-profile",
            "/api/auth/email-code/login/request","/api/auth/email-code/login/verify","/api/auth/email-code/login/link",
            "/api/auth/email-code/reset/request","/api/auth/email-code/reset/verify");
    private static final Set<String> V1_POSTS = Set.of("/api/v1/payments/razorpay/webhook","/api/v1/auth/refresh","/api/v1/auth/logout","/api/v1/auth/mfa/verify");

    public static boolean matches(String method,String path) {
        if (method.equals("POST") && V1_POSTS.contains(path)) return true;
        String legacy=path.startsWith("/api/v1/") ? "/api/"+path.substring(8) : path;
        if (method.equals("POST")) return POSTS.contains(legacy);
        if (!method.equals("GET")) return false;
        return legacy.equals("/api/doctors") || legacy.equals("/api/hospitals") || legacy.equals("/api/public/impact")
                || (path.startsWith("/api/v1/") && legacy.matches("/api/(doctors|hospitals)/[^/]+"));
    }

    public static boolean matches(HttpServletRequest request) {
        return matches(request.getMethod(),request.getRequestURI().substring(request.getContextPath().length()));
    }
}
