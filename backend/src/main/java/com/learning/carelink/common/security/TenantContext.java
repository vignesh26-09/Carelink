package com.learning.carelink.common.security;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

@Component
@RequestScope
public class TenantContext {
    public Account actor() {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        if(authentication==null || !(authentication.getPrincipal() instanceof AccountUserDetails user))
            throw new AccessDeniedException("Authentication required");
        return user.getAccount();
    }
    public String hospital() {
        Account actor=actor();
        if(actor.getRole()==Role.STAFF) return ClinicalScope.staffHospital(actor);
        if(actor.getRole()==Role.CLINIC_ADMIN && !actor.isMasterAdmin()) return ClinicalScope.hospital(actor);
        return null;
    }
    public String role() {
        Account actor=actor();
        if(actor.getRole()!=Role.CLINIC_ADMIN) return actor.getRole().name();
        return actor.isMasterAdmin()?"PLATFORM_ADMIN":"HOSPITAL_ADMIN";
    }
}
