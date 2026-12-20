package com.learning.carelink.auth.application;

import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.PendingEmail;

import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.notification.domain.PendingEmail.Event;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.patient.application.PatientProfileService;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.JwtService;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class GoogleSignInService {
    private final AccountAccessService accounts;
    private final PatientProfileService patients;
    private final PasswordEncoder passwords;
    private final JwtService tokens;
    private final EmailNotifications notifications;
    private final SecureRandom random = new SecureRandom();

    public record Identity(String subject, String email, boolean verified, String hostedDomain) {}

    @Transactional
    public Optional<AuthResponseDto> signIn(Identity identity) {
        String email = verifiedEmail(identity);
        String subject = identity.subject();
        var existing = accounts.findByEmailForUpdate(email);
        if (existing.isEmpty()) {
            if (accounts.existsByGoogleSubject(subject)) throw mismatchedAccount();
            return Optional.empty();
        }
        Account account = existing.filter(Account::isActive).filter(Account::isVerified)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Verify your existing CareLink account or contact your clinic before using Google sign-in."));
        if (account.getGoogleSubject() == null && !accounts.existsByGoogleSubject(subject)) {
            account.linkGoogle(subject);
        } else if (!subject.equals(account.getGoogleSubject())) {
            throw mismatchedAccount();
        }
        return Optional.of(session(account));
    }

    @Transactional
    public AuthResponseDto createPatient(Identity identity, String fullName, String bloodGroup, String emergencyContact) {
        String email = verifiedEmail(identity);
        if (accounts.existsByEmail(email) || accounts.existsByGoogleSubject(identity.subject())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A CareLink account already exists for this Google identity. Start Google sign-in again.");
        }
        // Google users can set their own password later through the existing reset flow.
        byte[] unavailablePassword = new byte[32];
        random.nextBytes(unavailablePassword);
        Account account = accounts.save(Account.builder().email(email)
                .password(passwords.encode(HexFormat.of().formatHex(unavailablePassword)))
                .role(Role.PATIENT).verified(true).googleSubject(identity.subject()).build());
        patients.save(PatientProfile.builder().account(account).fullName(fullName.strip())
                .bloodGroup(bloodGroup).emergencyContact(emergencyContact.strip()).build());
        return session(account);
    }

    private static String verifiedEmail(Identity identity) {
        String email = identity.email() == null ? "" : identity.email().strip().toLowerCase(Locale.ROOT);
        int separator = email.lastIndexOf('@');
        String domain = separator > 0 ? email.substring(separator + 1) : "";
        boolean authoritative = domain.equals("gmail.com") || (!domain.isEmpty()
                && domain.equalsIgnoreCase(identity.hostedDomain()));
        String subject = identity.subject();
        if (!identity.verified() || !authoritative || email.length() > 254
                || subject == null || subject.isBlank() || subject.length() > 255) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Use a verified Gmail or Google Workspace account, or sign in with your CareLink password.");
        }

        return email;
    }

    private static ResponseStatusException mismatchedAccount() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN,
                "This Google account is already linked or does not match. Use your CareLink password.");
    }

    private AuthResponseDto session(Account account) {
        return AuthResponseDto.builder().token(tokens.generateToken(new AccountUserDetails(account)))
                .email(account.getEmail()).role(account.getRole())
                .emailNotification(notifications.enqueue(account, Event.SIGN_IN)).build();
    }
}
