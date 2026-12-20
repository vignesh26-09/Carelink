package com.learning.carelink.auth.api;

import com.learning.carelink.auth.application.SessionService;
import com.learning.carelink.common.config.CarelinkProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SessionCookies {
    static final String NAME="carelink_refresh";
    private final SessionService sessions;
    private final CarelinkProperties properties;
    private final Environment environment;

    public SessionCookies(SessionService sessions,CarelinkProperties properties,Environment environment) {
        this.sessions=sessions;
        this.properties=properties;
        this.environment=environment;
    }

    public AuthResponseDto begin(AuthResponseDto proof,HttpServletRequest request,HttpServletResponse response) {
        return deliver(sessions.begin(proof,client(request)),request,response);
    }

    public AuthResponseDto deliver(SessionService.Issued issued,HttpServletRequest request,HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL,"no-store");
        if (issued==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"The session or verification code is invalid or expired.");
        if (issued.refreshToken()!=null) set(issued.refreshToken(),properties.security().jwt().refreshTtl(),request,response);
        return issued.response();
    }

    static SessionService.Client client(HttpServletRequest request) {
        String ip=com.learning.carelink.common.security.ClientAddress.literal(request.getRemoteAddr());
        return new SessionService.Client(request.getHeader("User-Agent"),ip);
    }

    void requireCsrf(HttpServletRequest request) {
        String origin=request.getHeader("Origin");
        var base=properties.mail().signInUrl();
        String appOrigin=base.getScheme()+"://"+base.getRawAuthority();
        if (!"1".equals(request.getHeader("X-CareLink-CSRF")) || (origin!=null && !origin.equals(appOrigin) && !properties.security().cors().allowedOrigins().contains(origin))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"The request origin could not be verified.");
        }
    }

    void clear(HttpServletRequest request,HttpServletResponse response) { set("",Duration.ZERO,request,response); }

    private void set(String value,Duration age,HttpServletRequest request,HttpServletResponse response) {
        boolean secure = request.isSecure() || environment.acceptsProfiles(Profiles.of("prod"));
        response.addHeader(HttpHeaders.SET_COOKIE,ResponseCookie.from(NAME,value).httpOnly(true).secure(secure)
                .sameSite("Strict").path("/api/v1/auth").maxAge(age).build().toString());
    }
}
