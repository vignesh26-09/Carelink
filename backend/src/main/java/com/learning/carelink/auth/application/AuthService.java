package com.learning.carelink.auth.application;

import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.auth.api.LoginRequestDto;
import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.JwtService;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final AccountAccessService accounts;
    private final JwtService jwtService;
    private final PasswordEncoder passwords;
    private final String unknownAccountHash;

    public AuthService(AccountAccessService accounts,JwtService jwtService,PasswordEncoder passwords) {
        this.accounts=accounts;
        this.jwtService=jwtService;
        this.passwords=passwords;
        this.unknownAccountHash=passwords.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponseDto login(LoginRequestDto dto) {
        String email=dto.getEmail().strip().toLowerCase(Locale.ROOT);
        if (dto.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) throw new BadCredentialsException("Invalid credentials");
        Account account=accounts.findByEmailForUpdate(email).orElse(null);
        boolean correct=passwords.matches(dto.getPassword(),account==null?unknownAccountHash:account.getPassword());
        if (!correct || account==null || !account.isActive()) throw new BadCredentialsException("Invalid credentials");
        if (!account.isVerified()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Verify your email before signing in.");
        if (passwords.upgradeEncoding(account.getPassword())) account.setPassword(passwords.encode(dto.getPassword()));
        return AuthResponseDto.builder().token(jwtService.generateToken(new AccountUserDetails(account)))
                .email(account.getEmail()).role(account.getRole()).build();
    }
}
