package com.learning.carelink.common.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Component @Order(Ordered.HIGHEST_PRECEDENCE+10) @RequiredArgsConstructor
public class RequestCorrelationFilter extends OncePerRequestFilter {
    public static final String REQUEST_ID="carelink.requestId";
    public static final String USER_HASH="carelink.userHash";
    private final OperationalMetrics metrics;
    private static final org.slf4j.Logger log=LoggerFactory.getLogger(RequestCorrelationFilter.class);
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        String id=UUID.randomUUID().toString();request.setAttribute(REQUEST_ID,id);response.setHeader("X-Request-Id",id);
        String previous=MDC.get("traceId");MDC.put("traceId",id);long start=System.nanoTime();
        try {chain.doFilter(request,response);}
        finally {
            String method=request.getMethod();String path=request.getRequestURI().substring(request.getContextPath().length());
            if(path.startsWith("/api/")) {
                Object mapping=request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                String route=mapping==null?"unmapped":mapping.toString();
                int status=response.getStatus();
                if(status>=400 && method.equals("POST")) failures(path);
                var event=log.atInfo().addKeyValue("httpMethod",method).addKeyValue("route",route).addKeyValue("status",status)
                        .addKeyValue("durationMs",(System.nanoTime()-start)/1_000_000);
                Object user=request.getAttribute(USER_HASH);if(user!=null) event.addKeyValue("userIdHash",user);
                event.log("API request");
            }
            if(previous==null) MDC.remove("traceId");else MDC.put("traceId",previous);
            MDC.remove("userIdHash");
        }
    }
    private void failures(String path) {
        String normalized=path.replaceFirst("^/api/v1/","/api/");
        if(normalized.equals("/api/auth/login")) metrics.loginFailure("password");
        else if(normalized.equals("/api/auth/email-code/login/verify") || normalized.equals("/api/auth/email-code/login/link")) metrics.loginFailure("email_code");
        else if(normalized.equals("/api/auth/google/exchange")) metrics.loginFailure("google");
        else if(normalized.equals("/api/auth/mfa/verify")) metrics.loginFailure("mfa");
        else if(normalized.matches("/api/(appointments/[^/]+/demo-pay|admin/invoices/[^/]+/refund)")) metrics.paymentRejected();
    }
}
