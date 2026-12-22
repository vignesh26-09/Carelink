package com.learning.carelink.auth.application;

import com.learning.carelink.auth.domain.AccountEmailCode.Purpose;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.common.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AuthRateLimiter {
    public enum Action { LOGIN, REQUEST, VERIFY, RESET }
    private final JdbcTemplate jdbc;
    private final CarelinkProperties properties;
    private final JwtService jwt;

    @Transactional(propagation=Propagation.REQUIRES_NEW,noRollbackFor=ResponseStatusException.class)
    public void check(Action action,String email,HttpServletRequest request) {
        var config=properties.security().rateLimit();
        int max=switch(action) {
            case LOGIN -> config.loginPerMinute();
            case REQUEST -> config.otpRequestPerHour();
            case VERIFY -> config.otpVerifyPer10Min();
            case RESET -> config.resetPerHour();
        };
        int seconds=switch(action) { case LOGIN -> 60; case VERIFY -> 600; default -> 3600; };
        String ipKey=action+":ip:"+request.getRemoteAddr();
        String accountKey=action+":account:"+email.strip().toLowerCase(Locale.ROOT);
        boolean ipAllowed=take(ipKey,max*4,seconds,action==Action.LOGIN);
        boolean accountAllowed=take(accountKey,max,seconds,action==Action.LOGIN);
        if (!ipAllowed || !accountAllowed) {
            long wait=Math.max(ipAllowed?0:remaining(ipKey),accountAllowed?0:remaining(accountKey));
            throw new com.learning.carelink.common.error.RetryAfterException(wait);
        }
    }

    private long remaining(String key) {
        return jdbc.queryForObject("SELECT greatest(1,ceil(extract(epoch from expires_at-now())))::bigint FROM auth_rate_limits WHERE key_hash=?",Long.class,jwt.emailCodeDigest(0,Purpose.LOGIN,key));
    }

    private boolean take(String key,int max,int seconds,boolean escalating) {
        String digest=jwt.emailCodeDigest(0,Purpose.LOGIN,key);
        Integer count=jdbc.queryForObject("""
            INSERT INTO auth_rate_limits(key_hash,attempts,expires_at) VALUES (?,1,now()+make_interval(secs=>?))
            ON CONFLICT(key_hash) DO UPDATE SET
              attempts=CASE WHEN auth_rate_limits.expires_at<=now() THEN 1 ELSE LEAST(auth_rate_limits.attempts+1,?) END,
              expires_at=CASE WHEN auth_rate_limits.expires_at<=now() THEN EXCLUDED.expires_at
                WHEN ? AND auth_rate_limits.attempts=? THEN now()+make_interval(secs=>LEAST(3600,?*(1<<LEAST(auth_rate_limits.penalty_level+1,6))))
                ELSE auth_rate_limits.expires_at END,
              penalty_level=CASE WHEN ? AND auth_rate_limits.expires_at>now() AND auth_rate_limits.attempts=?
                THEN LEAST(auth_rate_limits.penalty_level+1,6) ELSE auth_rate_limits.penalty_level END
            RETURNING attempts
            """,Integer.class,digest,seconds,max+1,escalating,max,seconds,escalating,max);
        return count!=null && count<=max;
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay=3600000)
    public void cleanup() {
        jdbc.update("DELETE FROM auth_rate_limits WHERE expires_at<now()-interval '1 day'");
        jdbc.update("DELETE FROM mfa_challenges WHERE expires_at<now()");
        jdbc.update("DELETE FROM refresh_tokens WHERE expires_at<now()-interval '14 days'");
    }
}
