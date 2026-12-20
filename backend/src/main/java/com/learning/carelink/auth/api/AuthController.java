package com.learning.carelink.auth.api;

import com.learning.carelink.account.application.AccountProfileService;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.patient.api.RegisterPatientDto;
import com.learning.carelink.doctor.api.RegisterDoctorDto;
import com.learning.carelink.auth.application.AuthService;
import com.learning.carelink.auth.application.RegistrationService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import com.learning.carelink.auth.api.LoginRequestDto;
@RestController
@RequestMapping({"/api/auth","/api/v1/auth"})
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final SessionCookies cookies;
    private final com.learning.carelink.auth.application.AuthRateLimiter limiter;
    private final RegistrationService registrations;
    private final com.learning.carelink.account.application.AccountProfileService profiles;

    @org.springframework.web.bind.annotation.GetMapping("/me")
    public java.util.Map<String,Object> me(
            @org.springframework.security.core.annotation.AuthenticationPrincipal com.learning.carelink.common.security.AccountUserDetails user) {
        return profiles.me(user);
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {}
    public record OtpVerification(@NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Pattern(regexp = "[0-9]{6}") String otp) {}

    @PostMapping("/register")
    @io.swagger.v3.oas.annotations.Operation(summary="Register patient")
    public ResponseEntity<Map<String, String>> registerPatient(@Valid @RequestBody RegisterPatientDto dto, jakarta.servlet.http.HttpServletRequest http) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.REQUEST,dto.getEmail(),http);
        String email = registrations.register(dto);
        return ResponseEntity.accepted().body(Map.of("email", email, "message", "Check your email for the verification code."));
    }

    @PostMapping("/verify-otp")
    @io.swagger.v3.oas.annotations.Operation(summary="Verify otp")
    public Map<String, String> verifyOtp(@Valid @RequestBody OtpVerification request, jakarta.servlet.http.HttpServletRequest http) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.VERIFY,request.email(),http);
        if (!registrations.verify(request.email(), request.otp())) {
            throw new IllegalArgumentException("The verification code is invalid or expired.");
        }
        return Map.of("message", "Email verified. You can now sign in.");
    }

    @PostMapping("/register-doctor")
    @io.swagger.v3.oas.annotations.Operation(summary="Register doctor")
    public ResponseEntity<Map<String, String>> registerDoctor(@Valid @RequestBody RegisterDoctorDto dto, jakarta.servlet.http.HttpServletRequest http) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.REQUEST,dto.getEmail(),http);
        String email = registrations.registerDoctor(dto);
        return ResponseEntity.accepted().body(Map.of("email", email, "message", "Check your email for the verification code."));
    }

    @PostMapping("/resend-otp")
    @io.swagger.v3.oas.annotations.Operation(summary="Resend otp")
    public ResponseEntity<Map<String, String>> resendOtp(@Valid @RequestBody EmailRequest request, jakarta.servlet.http.HttpServletRequest http) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.REQUEST,request.email(),http);
        registrations.resend(request.email());
        return ResponseEntity.accepted().body(Map.of("message", "If your account needs verification, a new code has been requested."));
    }

    @PostMapping("/login")
    @io.swagger.v3.oas.annotations.Operation(summary="Login")
    public ResponseEntity<AuthResponseDto> login(@Valid @RequestBody LoginRequestDto dto, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.LOGIN,dto.getEmail(),request);
        return ResponseEntity.ok(cookies.begin(authService.login(dto),request,response));
    }
    
    
}
