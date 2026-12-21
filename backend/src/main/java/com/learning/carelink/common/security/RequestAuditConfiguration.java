package com.learning.carelink.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class RequestAuditConfiguration implements WebMvcConfigurer {
    private static final String AUDIT_RECORD=RequestAuditConfiguration.class.getName()+".record";
    private record AuditRecord(long actor,String role,String method,String resource,UUID entity,String hospital,String ip,String requestId) {}
    private final JdbcTemplate jdbc;
    private final TenantContext tenant;

    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) {
                var auth=SecurityContextHolder.getContext().getAuthentication();
                if(auth==null || !(auth.getPrincipal() instanceof AccountUserDetails)) return true;
                String pattern=String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
                String resource=pattern.replaceFirst("^/api/(v1/)?","").split("/")[0];
                if(resource.isBlank() || resource.length()>64) resource="api";
                UUID entity=null;
                for(String segment:request.getRequestURI().split("/")) {
                    if(segment.matches("[a-fA-F0-9-]{36}")) {
                        try { entity=UUID.fromString(segment); } catch(IllegalArgumentException ignored) { }
                        break;
                    }
                }
                String requestId=(String)request.getAttribute(com.learning.carelink.common.observability.RequestCorrelationFilter.REQUEST_ID);
                if(requestId==null) requestId=UUID.randomUUID().toString();
                response.setHeader("X-Request-Id",requestId);
                String ip=ClientAddress.literal(request.getRemoteAddr());
                String hospital=tenant.hospital();
                if(hospital==null && resource.equals("appointments") && entity!=null) {
                    hospital=jdbc.query("SELECT hospital_id FROM appointments WHERE public_id=?",(rs,n)->rs.getString(1),entity).stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
                }
                AuditRecord record=new AuditRecord(tenant.actor().getId(),tenant.role(),request.getMethod(),resource,entity,hospital,ip,requestId);
                append(record,"ATTEMPT");
                request.setAttribute(AUDIT_RECORD,record);
                return true;
            }
            @Override public void afterCompletion(HttpServletRequest request,HttpServletResponse response,Object handler,Exception failure) {
                if(request.getAttribute(AUDIT_RECORD) instanceof AuditRecord record) {
                    String outcome=failure!=null || response.getStatus()>=400?"FAILED":"SUCCEEDED";
                    append(record,outcome);
                }
            }
        }).addPathPatterns("/api/**");
    }

    private void append(AuditRecord record,String outcome) {
        jdbc.update("INSERT INTO audit_log(actor_id,role,action,entity_type,entity_id,hospital_id,ip,request_id) VALUES (?,?,?,?,?,(SELECT id FROM hospitals WHERE id=?),CAST(? AS inet),?)",
                record.actor(),record.role(),record.method()+"_"+outcome,record.resource(),record.entity(),record.hospital(),record.ip(),record.requestId());
    }
}
