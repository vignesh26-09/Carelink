package com.learning.carelink.auth.api;

import com.learning.carelink.auth.application.SessionService;
import com.learning.carelink.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import com.learning.carelink.common.security.AccountUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
public class SessionController {
    private final SessionService sessions;
    private final SessionCookies cookies;
    private final com.learning.carelink.auth.application.AuthRateLimiter limiter;

    public SessionController(SessionService sessions, SessionCookies cookies,com.learning.carelink.auth.application.AuthRateLimiter limiter) {
        this.limiter=limiter;
        this.sessions=sessions;
        this.cookies=cookies;
    }

    @PostMapping("/refresh")
    @Operation(summary="Rotate a refresh token")
    public AuthResponseDto refresh(@CookieValue(name=SessionCookies.NAME,required=false) String token,
                                   HttpServletRequest request,HttpServletResponse response) {
        cookies.requireCsrf(request);
        return cookies.deliver(sessions.refresh(token,SessionCookies.client(request)),request,response);
    }

    @PostMapping("/logout")
    @Operation(summary="Revoke current session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name=SessionCookies.NAME,required=false) String token,
                       HttpServletRequest request,HttpServletResponse response) {
        cookies.requireCsrf(request);
        sessions.logout(token);
        cookies.clear(request,response);
    }

    @PostMapping("/logout-all")
    @Operation(summary="Revoke all account sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@AuthenticationPrincipal AccountUserDetails user,HttpServletRequest request,HttpServletResponse response) {
        cookies.requireCsrf(request);
        sessions.logoutAll(user);
        cookies.clear(request,response);
    }

    @GetMapping("/sessions")
    @Operation(summary="List active sessions")
    public PageResponse<SessionService.Session> list(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return sessions.sessions(user.getAccount().getId(),page,size);
    }

    @DeleteMapping("/sessions/{id}")
    @Operation(summary="Revoke a session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        sessions.revoke(user.getAccount().getId(),id);
    }

    public record Enrolment(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=72) String password) {}

    @PostMapping("/mfa/enrol")
    @Operation(summary="Begin authenticator enrollment")
    public AuthResponseDto enrol(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody Enrolment enrollment,HttpServletRequest request,HttpServletResponse response) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.LOGIN,user.getUsername(),request);
        var issued=sessions.enrol(user,enrollment.password());
        if(issued==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Authenticator is already enabled or the password was incorrect.");
        return cookies.deliver(issued,request,response);
    }

    public record PasswordChange(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max=72) String currentPassword,
                                 @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(min=12,max=72) String newPassword) {}

    @PostMapping("/change-password")
    @Operation(summary="Change account password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody PasswordChange change,
                               HttpServletRequest request,HttpServletResponse response) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.LOGIN,user.getUsername(),request);
        if (!sessions.changePassword(user,change.currentPassword(),change.newPassword()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"The current password is incorrect.");
        cookies.clear(request,response);
    }

    public record Verification(@Pattern(regexp="[a-f0-9]{64}") @jakarta.validation.constraints.NotNull String challenge,
                               @Pattern(regexp="[0-9]{6}|[a-f0-9]{24}") @jakarta.validation.constraints.NotNull String code) {}

    @PostMapping("/mfa/verify")
    @Operation(summary="Verify authenticator or recovery code")
    public AuthResponseDto verify(@Valid @RequestBody Verification verification,HttpServletRequest request,HttpServletResponse response) {
        limiter.check(com.learning.carelink.auth.application.AuthRateLimiter.Action.VERIFY,verification.challenge(),request);
        return cookies.deliver(sessions.verify(verification.challenge(),verification.code(),SessionCookies.client(request)),request,response);
    }
}
