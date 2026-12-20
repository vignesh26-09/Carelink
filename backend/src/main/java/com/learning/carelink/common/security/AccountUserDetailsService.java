package com.learning.carelink.common.security;
import com.learning.carelink.account.application.AccountAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountUserDetailsService implements UserDetailsService{
     private final AccountAccessService accountRepository;
    @Override 
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException{
                 return accountRepository.findByEmail(email)
                 .map(AccountUserDetails :: new)
                 .orElseThrow(()-> new UsernameNotFoundException("User not found"));
    }
}
