package com.learning.carelink.auth.application;

import com.learning.carelink.notification.application.AccountMailService;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.PendingEmail;

import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.auth.domain.AccountEmailCode;
import com.learning.carelink.auth.domain.AccountEmailCode.Purpose;
import com.learning.carelink.notification.domain.PendingEmail.Event;
import com.learning.carelink.auth.domain.AccountEmailCodeRepository;
import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class EmailCodeService {
    private final AccountAccessService accounts;
    private final AccountEmailCodeRepository codes;
    private final AccountMailService mail;
    private final EmailNotifications notifications;
    private final PasswordEncoder passwords;
    private final JwtService jwt;
    private final TransactionTemplate transactions;
    private final Executor accountEmailExecutor;
    private final SecureRandom random = new SecureRandom();

    public void request(String email, Purpose purpose) {
        if (!mail.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Email codes are currently unavailable.");
        }
        String recipient = normalize(email);
        try {
            accountEmailExecutor.execute(() -> {
                ChallengeProof proof = transactions.execute(status -> issue(recipient, purpose));
                if (proof != null) mail.sendCode(recipient, purpose, proof.code(), proof.linkToken());
            });
        } catch (RejectedExecutionException ex) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another code.");
        }
    }

    private record ChallengeProof(String code, String linkToken) {}

    private ChallengeProof issue(String email, Purpose purpose) {
        Account account = activeAccount(email).orElse(null);
        if (account == null || mail.isDevelopmentAccount(email)) return null;

        AccountEmailCode challenge = codes.findByAccountIdAndPurpose(account.getId(), purpose)
                .orElseGet(() -> new AccountEmailCode(account.getId(), purpose));
        Instant now = Instant.now();
        if (!challenge.canIssue(now)) return null;

        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        String linkToken = null;
        String linkDigest = null;
        if (purpose == Purpose.LOGIN) {
            byte[] tokenBytes = new byte[32];
            random.nextBytes(tokenBytes);
            linkToken = HexFormat.of().formatHex(tokenBytes);
            linkDigest = jwt.emailCodeDigest(account.getId(), purpose, linkToken);
        }
        challenge.issue(jwt.emailCodeDigest(account.getId(), purpose, code), linkDigest, now);
        codes.save(challenge);
        return new ChallengeProof(code, linkToken);
    }

    @Transactional
    public Optional<AuthResponseDto> login(String email, String code) {
        return activeAccount(normalize(email))
                .filter(account -> consume(account, Purpose.LOGIN, code))
                .map(this::session);
    }

    @Transactional
    public Optional<AuthResponseDto> loginWithLink(String email, String token) {
        return activeAccount(normalize(email))
                .filter(account -> {
                    AccountEmailCode challenge = codes.findByAccountIdAndPurpose(account.getId(), Purpose.LOGIN).orElse(null);
                    if (challenge == null || !challenge.canVerify(Instant.now())
                            || !matches(challenge.getLinkDigest(), jwt.emailCodeDigest(account.getId(), Purpose.LOGIN, token))) {
                        return false;
                    }
                    challenge.invalidate();
                    return true;
                })
                .map(this::session);
    }

    private AuthResponseDto session(Account account) {
        return AuthResponseDto.builder()
                .token(jwt.generateToken(new AccountUserDetails(account)))
                .email(account.getEmail())
                .role(account.getRole())
                .emailNotification(notifications.enqueue(account, Event.SIGN_IN))
                .build();
    }

    @Transactional
    public boolean reset(String email, String code, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("The password must fit within 72 UTF-8 bytes.");
        }
        Account account = activeAccount(normalize(email)).orElse(null);
        if (account == null || !consume(account, Purpose.RESET, code)) return false;

        account.resetPassword(passwords.encode(password));
        codes.findByAccountIdAndPurpose(account.getId(), Purpose.LOGIN).ifPresent(AccountEmailCode::invalidate);
        notifications.enqueue(account, Event.PASSWORD_RESET);
        return true;
    }

    private boolean consume(Account account, Purpose purpose, String code) {
        AccountEmailCode challenge = codes.findByAccountIdAndPurpose(account.getId(), purpose).orElse(null);
        if (challenge == null || !challenge.canVerify(Instant.now())) return false;

        String digest = jwt.emailCodeDigest(account.getId(), purpose, code);
        boolean valid = matches(challenge.getDigest(), digest);
        if (valid) challenge.invalidate();
        else challenge.recordFailure();
        return valid;
    }

    private static boolean matches(String expected, String actual) {
        return expected != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                actual.getBytes(StandardCharsets.US_ASCII));
    }

    private Optional<Account> activeAccount(String email) {
        return accounts.findByEmailForUpdate(email).filter(account -> account.isActive() && account.isVerified());
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
