package com.learning.carelink.auth.application;

import com.learning.carelink.notification.domain.PendingEmail;

import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.auth.api.LoginRequestDto;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.JwtService;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.PendingEmail.Event;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final EmailNotifications notifications;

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
