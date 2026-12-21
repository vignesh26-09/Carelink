package com.learning.carelink.auth.application;

import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.DataCipher;
import com.learning.carelink.common.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SessionService {
    private final JdbcTemplate jdbc;
    private final AccountAccessService accounts;
    private final JwtService jwt;
    private final CarelinkProperties properties;
    private final DataCipher cipher;
    private final com.learning.carelink.notification.application.EmailNotifications notifications;
    private final org.springframework.security.crypto.password.PasswordEncoder passwords;
    private final SecureRandom random = new SecureRandom();

    public record Issued(AuthResponseDto response, String refreshToken) {}
    public record Session(UUID id, Instant createdAt, Instant expiresAt, String userAgent) {}
    public record Client(String userAgent,String ip) {}
    private record Refresh(long accountId, UUID family, Instant expires, boolean revoked, int revision) {}
    private record Challenge(long accountId, int revision, String setup, Instant expires, int attempts) {}
    private record Credential(String secret, long lastStep) {}

    @Transactional
    public Issued begin(AuthResponseDto proof, Client client) {
        Account account = accounts.findByEmailForUpdate(proof.getEmail()).orElseThrow();
        if (!account.isActive() || !jwt.isTokenValid(proof.getToken(), new AccountUserDetails(account))) return null;
        if (credential(account.getId()) != null || required(account)) return challenge(account);
        return issue(account, UUID.randomUUID(), client, true);
    }

    private boolean required(Account account) {
        String role = account.getRole().name();
        if (role.equals("CLINIC_ADMIN")) role = account.isMasterAdmin() ? "PLATFORM_ADMIN" : "HOSPITAL_ADMIN";
        return properties.security().mfa().requiredRoles().contains(role);
    }

    @Transactional
    public Issued enrol(AccountUserDetails user,String password) {
        Account account = accounts.findByIdForUpdate(user.getAccount().getId()).orElseThrow();
        if (credential(account.getId()) != null || !passwords.matches(password,account.getPassword())) return null;
        return challenge(account);
    }

    private Issued challenge(Account account) {
        String token = randomToken(32);
        String secret = credential(account.getId()) == null ? Totp.newSecret() : null;
        jdbc.update("DELETE FROM mfa_challenges WHERE account_id=?", account.getId());
        jdbc.update("INSERT INTO mfa_challenges(proof_hash,account_id,password_revision,encrypted_setup_secret,expires_at) VALUES (?,?,?,?,now()+interval '5 minutes')",
                hash(token), account.getId(), account.getPasswordRevision(), secret == null ? null : cipher.encrypt(secret, purpose(account.getId())));
        return new Issued(AuthResponseDto.builder().email(account.getEmail()).role(account.getRole())
                .mfaChallenge(token).mfaSetupKey(secret).build(), null);
    }

    @Transactional
    public Issued verify(String token, String code, Client client) {
        String digest = hash(token);
        var candidates = jdbc.query("SELECT account_id,password_revision,encrypted_setup_secret,expires_at,attempts FROM mfa_challenges WHERE proof_hash=?",
                (rs,n) -> new Challenge(rs.getLong(1),rs.getInt(2),rs.getString(3),rs.getTimestamp(4).toInstant(),rs.getInt(5)), digest);
        if (candidates.isEmpty()) return null;
        Account account = accounts.findByIdForUpdate(candidates.getFirst().accountId()).orElseThrow();
        var rows = jdbc.query("SELECT account_id,password_revision,encrypted_setup_secret,expires_at,attempts FROM mfa_challenges WHERE proof_hash=? FOR UPDATE",
                (rs,n) -> new Challenge(rs.getLong(1),rs.getInt(2),rs.getString(3),rs.getTimestamp(4).toInstant(),rs.getInt(5)), digest);
        if (rows.isEmpty()) return null;
        Challenge challenge = rows.getFirst();
        if (!account.isActive() || !account.isVerified() || account.getPasswordRevision()!=challenge.revision()
                || !Instant.now().isBefore(challenge.expires()) || challenge.attempts() >= 5) return null;
        Credential existing = credential(account.getId());
        boolean setup = existing == null && challenge.setup()!=null;
        String secret = setup ? challenge.setup() : existing == null ? null : existing.secret();
        long step = secret == null ? -1 : Totp.verify(cipher.decrypt(secret, purpose(account.getId())), code,
                setup ? -1 : existing.lastStep(), Instant.now());
        boolean recovered = !setup && step < 0 && jdbc.update("DELETE FROM mfa_recovery_codes WHERE account_id=? AND code_hash=?",account.getId(),hash(code)) == 1;
        if (step < 0 && !recovered) {
            jdbc.update("UPDATE mfa_challenges SET attempts=attempts+1 WHERE proof_hash=?", digest);
            return null;
        }
        List<String> recovery = null;
        if (setup) {
            jdbc.update("INSERT INTO mfa_credentials(account_id,encrypted_secret,last_step) VALUES (?,?,?)",account.getId(),secret,step);
            account.invalidateSessions();
            accounts.save(account);
            jdbc.update("UPDATE refresh_tokens SET revoked_at=now() WHERE account_id=? AND revoked_at IS NULL",account.getId());
            recovery = new ArrayList<>();
            for (int i=0;i<8;i++) {
                String value = randomToken(12);
                recovery.add(value);
                jdbc.update("INSERT INTO mfa_recovery_codes(account_id,code_hash) VALUES (?,?)",account.getId(),hash(value));
            }
        } else if (!recovered) {
            jdbc.update("UPDATE mfa_credentials SET last_step=? WHERE account_id=?",step,account.getId());
        }
        jdbc.update("DELETE FROM mfa_challenges WHERE proof_hash=?",digest);
        Issued issued = issue(account, UUID.randomUUID(), client, true);
        issued.response().setRecoveryCodes(recovery);
        return issued;
    }

    private Credential credential(long id) {
        return jdbc.query("SELECT encrypted_secret,last_step FROM mfa_credentials WHERE account_id=?",
                (rs,n) -> new Credential(rs.getString(1),rs.getLong(2)),id).stream().findFirst().orElse(null);
    }

    @Transactional
    public Issued refresh(String token, Client client) {
        if (token == null || !token.matches("[a-f0-9]{64}")) return null;
        String digest = hash(token);
        Refresh first = find(digest);
        if (first == null) return null;
        Account account = accounts.findByIdForUpdate(first.accountId()).orElseThrow();
        Refresh current = find(digest);
        if (current == null) return null;
        if (current.revoked() || !account.isActive() || !account.isVerified() || account.getPasswordRevision()!=current.revision()) {
            revokeFamily(current.accountId(),current.family());
            return null;
        }
        if (!Instant.now().isBefore(current.expires())) return null;
        jdbc.update("UPDATE refresh_tokens SET revoked_at=now() WHERE token_hash=?",digest);
        return issue(account,current.family(),client,false);
    }

    private Refresh find(String digest) {
        return jdbc.query("SELECT account_id,family_id,expires_at,revoked_at,password_revision FROM refresh_tokens WHERE token_hash=?",
                (rs,n) -> new Refresh(rs.getLong(1),rs.getObject(2,UUID.class),rs.getTimestamp(3).toInstant(),rs.getTimestamp(4)!=null,rs.getInt(5)),digest)
                .stream().findFirst().orElse(null);
    }

    private Issued issue(Account account, UUID family, Client client, boolean newSession) {
        String token = randomToken(32);
        String agent=client.userAgent();
        String safeAgent=agent==null?null:agent.substring(0,Math.min(256,agent.length()));
        jdbc.update("INSERT INTO refresh_tokens(account_id,token_hash,family_id,expires_at,password_revision,user_agent,ip) VALUES (?,?,?,?,?,?,CAST(? AS inet))",
                account.getId(),hash(token),family,java.sql.Timestamp.from(Instant.now().plus(properties.security().jwt().refreshTtl())),account.getPasswordRevision(),safeAgent,client.ip());
        String notice=null;
        if (newSession) {
            jdbc.update("UPDATE accounts SET last_login_at=now() WHERE id=?",account.getId());
            notice=notifications.enqueue(account,com.learning.carelink.notification.domain.NotificationTemplate.SIGN_IN);
        }
        String access = jwt.generateToken(Map.of("sid",family.toString()),new AccountUserDetails(account));
        return new Issued(AuthResponseDto.builder().token(access).email(account.getEmail()).role(account.getRole()).emailNotification(notice).build(),token);
    }

    public boolean isActive(long accountId, String family) {
        if (family == null) return false;
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM refresh_tokens WHERE account_id=? AND family_id=? AND revoked_at IS NULL AND expires_at>now())",Boolean.class,accountId,UUID.fromString(family)));
    }

    @Transactional
    public void logout(String token) {
        if (token == null || !token.matches("[a-f0-9]{64}")) return;
        Refresh row = find(hash(token));
        if (row != null) {
            accounts.findByIdForUpdate(row.accountId());
            revokeFamily(row.accountId(),row.family());
        }
    }

    @Transactional
    public void logoutAll(AccountUserDetails user) {
        Account account = accounts.findByIdForUpdate(user.getAccount().getId()).orElseThrow();
        account.invalidateSessions();
        accounts.save(account);
        jdbc.update("UPDATE refresh_tokens SET revoked_at=now() WHERE account_id=? AND revoked_at IS NULL",account.getId());
    }

    @Transactional
    public boolean changePassword(AccountUserDetails user,String current,String replacement) {
        com.learning.carelink.common.security.PasswordPolicy.check(replacement);
        Account account=accounts.findByIdForUpdate(user.getAccount().getId()).orElseThrow();
        if (!passwords.matches(current,account.getPassword())) return false;
        if (replacement.getBytes(StandardCharsets.UTF_8).length>72) throw new IllegalArgumentException("Password must fit within 72 UTF-8 bytes.");
        account.resetPassword(passwords.encode(replacement));
        accounts.save(account);
        jdbc.update("UPDATE refresh_tokens SET revoked_at=now() WHERE account_id=? AND revoked_at IS NULL",account.getId());
        jdbc.update("DELETE FROM mfa_challenges WHERE account_id=?",account.getId());
        notifications.enqueue(account,com.learning.carelink.notification.domain.NotificationTemplate.PASSWORD_RESET);
        return true;
    }

    @Transactional
    public void revoke(long accountId, UUID family) {
        accounts.findByIdForUpdate(accountId);
        revokeFamily(accountId,family);
    }

    private void revokeFamily(long accountId, UUID family) {
        jdbc.update("UPDATE refresh_tokens SET revoked_at=now() WHERE account_id=? AND family_id=? AND revoked_at IS NULL",accountId,family);
    }

    public com.learning.carelink.common.api.PageResponse<Session> sessions(long accountId,int page,int size) {
        var request=com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE account_id=? AND revoked_at IS NULL AND expires_at>now()",Long.class,accountId);
        var content=jdbc.query("SELECT family_id,created_at,expires_at,user_agent FROM refresh_tokens WHERE account_id=? AND revoked_at IS NULL AND expires_at>now() ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                (rs,n) -> new Session(rs.getObject(1,UUID.class),rs.getTimestamp(2).toInstant(),rs.getTimestamp(3).toInstant(),rs.getString(4)),accountId,size,request.getOffset());
        return new com.learning.carelink.common.api.PageResponse<>(content,page,size,total,(int)Math.ceil((double)total/size));
    }

    private String randomToken(int bytes) {
        byte[] value=new byte[bytes]; random.nextBytes(value); return HexFormat.of().formatHex(value);
    }
    private static String purpose(long id) { return "mfa:"+id; }
    private static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 unavailable"); }
    }
}
