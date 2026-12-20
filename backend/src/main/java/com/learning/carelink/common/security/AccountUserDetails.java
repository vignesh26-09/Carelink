package com.learning.carelink.common.security;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.Role;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;
import java.util.Collection;
public class AccountUserDetails implements UserDetails {
    private final Account account;
    public AccountUserDetails (Account account){
           this.account=account;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities(){
        if (account.getRole() == Role.DOCTOR && !account.isDoctorApproved()) {
            return List.of(new SimpleGrantedAuthority("ROLE_PENDING_DOCTOR"));
        }
        if (account.getRole() == Role.CLINIC_ADMIN && account.isMasterAdmin()) {
            return List.of(new SimpleGrantedAuthority("ROLE_CLINIC_ADMIN"), new SimpleGrantedAuthority("ROLE_MASTER_ADMIN"));
        }
        if (account.getRole() == Role.CLINIC_ADMIN && account.getHospitalId() != null) {
            return List.of(new SimpleGrantedAuthority("ROLE_HOSPITAL_ADMIN"));
        }
        return List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole().name()));
    }

    @Override
    public String getPassword(){
        return account.getPassword();
    }

    @Override 
    public String getUsername(){
        return account.getEmail();
    }

    @Override
    public boolean isAccountNonExpired(){
        return true;
    }

    @Override
    public boolean isAccountNonLocked(){
        return true;
    }
    @Override
    public boolean isCredentialsNonExpired(){
        return true;
    }
    @Override
    public boolean isEnabled(){
        return account.isActive();
    }
    //Optional
    public Account getAccount(){
       return this.account;
    }
}
