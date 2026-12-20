package com.learning.carelink.auth.api;

import com.learning.carelink.auth.domain.AccountEmailCode;

import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.auth.domain.AccountEmailCode.Purpose;
import com.learning.carelink.auth.application.EmailCodeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/api/auth/email-code","/api/v1/auth/email-code"})
@RequiredArgsConstructor
public class EmailCodeController {
    private final EmailCodeService codes;
    private final SessionCookies cookies;
    private final com.learning.carelink.auth.application.AuthRateLimiter limiter;

    public record CodeRequest(@NotBlank @Email @Size(max = 254) String email) {}
    public record LoginVerification(@NotBlank @Email @Size(max = 254) String email,
                                    @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {}
    public record LinkVerification(@NotBlank @Email @Size(max = 254) String email,
                                   @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String token) {}
    public record PasswordReset(@NotBlank @Email @Size(max = 254) String email,
                                @NotBlank @Pattern(regexp = "[0-9]{6}") String code,
                                @NotBlank @Size(min = 12, max = 72) String password) {}

    @PostMapping("/login/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @io.swagger.v3.oas.annotations.Operation(summary="Request login")
    public void requestLogin(@Valid @RequestBody CodeRequest request, jakarta.servlet.http.HttpServletRequest http) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.REQUEST,request.email(),http);
        codes.request(request.email(), Purpose.LOGIN);
    }

    @PostMapping("/reset/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @io.swagger.v3.oas.annotations.Operation(summary="Request reset")
    public void requestReset(@Valid @RequestBody CodeRequest request, jakarta.servlet.http.HttpServletRequest http) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.RESET,request.email(),http);
        codes.request(request.email(), Purpose.RESET);
    }

    @PostMapping("/login/verify")
    @io.swagger.v3.oas.annotations.Operation(summary="Login")
    public AuthResponseDto login(@Valid @RequestBody LoginVerification request, jakarta.servlet.http.HttpServletRequest http, jakarta.servlet.http.HttpServletResponse response) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.VERIFY,request.email(),http);
        return cookies.begin(codes.login(request.email(), request.code())
                .orElseThrow(() -> new IllegalArgumentException("The code is incorrect or expired.")),http,response);
    }

    @PostMapping("/login/link")
    @io.swagger.v3.oas.annotations.Operation(summary="Login with link")
    public AuthResponseDto loginWithLink(@Valid @RequestBody LinkVerification request, jakarta.servlet.http.HttpServletRequest http, jakarta.servlet.http.HttpServletResponse response) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.VERIFY,request.email(),http);
        return cookies.begin(codes.loginWithLink(request.email(), request.token())
                .orElseThrow(() -> new IllegalArgumentException("The sign-in link is invalid or expired.")),http,response);
    }

    @PostMapping("/reset/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Reset")
    public void reset(@Valid @RequestBody PasswordReset request, jakarta.servlet.http.HttpServletRequest http) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.VERIFY,request.email(),http);
        if (!codes.reset(request.email(), request.code(), request.password())) {
            throw new IllegalArgumentException("The code is incorrect or expired.");
        }
    }
}
