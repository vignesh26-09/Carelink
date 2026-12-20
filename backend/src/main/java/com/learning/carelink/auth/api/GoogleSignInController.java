package com.learning.carelink.auth.api;

import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.auth.application.GoogleSignInService;
import com.learning.carelink.auth.application.GoogleSignInService.Identity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import com.learning.carelink.common.config.CarelinkProperties;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;

@RestController
public class GoogleSignInController {
    static final String HANDOFF = GoogleSignInController.class.getName() + ".handoff";
    private static final int HANDOFF_SECONDS = 120;
    private static final int PROFILE_SECONDS = 900;
    private final GoogleSignInService signIn;
    private final SessionCookies cookies;
    private final URI frontend;
    private final SecureRandom random = new SecureRandom();

    public GoogleSignInController(GoogleSignInService signIn, CarelinkProperties properties, SessionCookies cookies) {
        this.cookies=cookies;
        this.signIn = signIn;
        this.frontend = properties.mail().signInUrl();
    }

    public String callbackUrl() {
        return frontend.resolve("/login/oauth2/code/google").toASCIIString();
    }

    @GetMapping("/oauth2/authorization/google")
    @io.swagger.v3.oas.annotations.Operation(summary="Unavailable")
    public ResponseEntity<Void> unavailable() {
        return ResponseEntity.status(HttpStatus.FOUND).location(landing("unavailable")).build();
    }

    public void finish(HttpServletRequest request, HttpServletResponse response, OidcUser user) throws IOException {
        invalidate(request);
        var token = user.getIdToken();
        var identity = new Identity(token.getSubject(), token.getEmail(),
                Boolean.TRUE.equals(token.getEmailVerified()), token.getClaimAsString("hd"));
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String proof = HexFormat.of().formatHex(secret);
        HttpSession session = request.getSession(true);
        session.setMaxInactiveInterval(HANDOFF_SECONDS);
        session.setAttribute(HANDOFF, new PendingSignIn(proof, identity, Instant.now().plusSeconds(HANDOFF_SECONDS), false));
        response.sendRedirect(landing(proof).toASCIIString());
    }

    public void fail(HttpServletRequest request, HttpServletResponse response) throws IOException {
        invalidate(request);
        response.sendRedirect(landing("failed").toASCIIString());
    }

    @PostMapping({"/api/auth/google/exchange","/api/v1/auth/google/exchange"})
    @io.swagger.v3.oas.annotations.Operation(summary="Exchange")
    public ResponseEntity<?> exchange(@Valid @RequestBody Exchange request, HttpServletRequest http, HttpServletResponse response) {
        HttpSession session = http.getSession(false);
        if (session == null) throw expired();
        synchronized (WebUtils.getSessionMutex(session)) {
            PendingSignIn pending = requireHandoff(session, request.proof());
            if (!pending.profileRequired()) {
                var result = signIn.signIn(pending.identity());
                if (result.isPresent()) {
                    session.removeAttribute(HANDOFF);
                    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cookies.begin(result.get(),http,response));
                }
                session.setMaxInactiveInterval(PROFILE_SECONDS);
                session.setAttribute(HANDOFF, new PendingSignIn(pending.proof(), pending.identity(),
                        Instant.now().plusSeconds(PROFILE_SECONDS), true));
            }
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(new ProfileRequired(true, pending.identity().email()));
        }
    }

    @PostMapping({"/api/auth/google/complete-profile","/api/v1/auth/google/complete-profile"})
    @io.swagger.v3.oas.annotations.Operation(summary="Complete profile")
    public ResponseEntity<AuthResponseDto> completeProfile(@Valid @RequestBody ProfileDetails request, HttpServletRequest http, HttpServletResponse response) {
        HttpSession session = http.getSession(false);
        if (session == null) throw expired();
        synchronized (WebUtils.getSessionMutex(session)) {
            PendingSignIn pending = requireHandoff(session, request.proof());
            if (!pending.profileRequired()) throw expired();
            var result = signIn.createPatient(pending.identity(), request.fullName(), request.bloodGroup(), request.emergencyContact());
            session.removeAttribute(HANDOFF);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cookies.begin(result,http,response));
        }
    }

    private static PendingSignIn requireHandoff(HttpSession session, String proof) {
        var pending = (PendingSignIn) session.getAttribute(HANDOFF);
        if (pending == null || !Instant.now().isBefore(pending.expiresAt())
                || !MessageDigest.isEqual(pending.proof().getBytes(StandardCharsets.US_ASCII),
                        proof.getBytes(StandardCharsets.US_ASCII))) {
            throw expired();
        }
        return pending;
    }

    public record Exchange(@NotBlank @Pattern(regexp = "[a-f0-9]{64}") String proof) {}
    public record ProfileDetails(
            @NotBlank @Pattern(regexp = "[a-f0-9]{64}") String proof,
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Pattern(regexp = "(?:A|B|AB|O)[+-]|Unknown", message = "Choose a blood group") String bloodGroup,
            @NotBlank @Size(max = 32)
            @Pattern(regexp = "(?=(?:[^0-9]*[0-9]){7})[0-9+(). -]+", message = "Enter a valid phone number")
            String emergencyContact) {}
    private record ProfileRequired(boolean profileRequired, String email) {}
    private record PendingSignIn(String proof, Identity identity, Instant expiresAt, boolean profileRequired) {}

    private URI landing(String result) {
        return frontend.resolve("#carelink-google-sign-in=" + result);
    }

    private static void invalidate(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    private static ResponseStatusException expired() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "This Google sign-in has expired. Try again.");
    }
}
