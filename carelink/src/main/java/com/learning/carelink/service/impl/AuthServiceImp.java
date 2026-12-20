package com.learning.carelink.service.impl;

import com.learning.carelink.dto.AuthResponseDto;
import com.learning.carelink.dto.LoginRequestDto;
import com.learning.carelink.entity.Account;
import com.learning.carelink.security.AccountUserDetails;
import com.learning.carelink.security.JwtService;
import com.learning.carelink.service.EmailNotifications;
import com.learning.carelink.entity.PendingEmail.Event;
import com.learning.carelink.service.AuthService;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthServiceImp implements AuthService {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final EmailNotifications notifications;

    @Override
    public AuthResponseDto login(LoginRequestDto dto) {
        String email = dto.getEmail().strip().toLowerCase(Locale.ROOT);
        var authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, dto.getPassword()));
        var user = (AccountUserDetails) authentication.getPrincipal();
        Account account = user.getAccount();
        if (!account.isVerified()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your email before signing in.");
        }

        return AuthResponseDto.builder()
                .token(jwtService.generateToken(user))
                .email(account.getEmail())
                .role(account.getRole())
                .emailNotification(notifications.enqueue(account, Event.SIGN_IN))
                .build();
    }
}
