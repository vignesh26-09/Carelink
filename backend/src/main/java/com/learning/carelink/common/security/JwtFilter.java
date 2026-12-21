package com.learning.carelink.common.security;

import java.io.IOException;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;

import io.micrometer.common.lang.NonNull;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.filter.OncePerRequestFilter;
import lombok.RequiredArgsConstructor;
@Component
@RequiredArgsConstructor
public class JwtFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final com.learning.carelink.auth.application.SessionService sessions;
    private final UserDetailsService userDetailsService; 

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return PublicEndpoints.matches(request) || request.getRequestURI().substring(request.getContextPath().length()).equals("/actuator/prometheus");
    }

    @Override
    protected   void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response , @NonNull FilterChain filterChain) throws ServletException ,IOException{
         final String authHeader =request.getHeader("Authorization");
         final String jwt;
         final String userEmail;
        if(authHeader == null ||  !authHeader.startsWith("Bearer ")){
            filterChain.doFilter(request , response);
            return;
        }   
        jwt=  authHeader.substring(7);
        try {
        userEmail =jwtService.extractUsername(jwt);
        if(userEmail != null && SecurityContextHolder.getContext().getAuthentication()==null){
            UserDetails userDetails = this.userDetailsService.loadUserByUsername(userEmail);
            if (userDetails.isEnabled() && jwtService.isTokenValid(jwt, userDetails)
                    && userDetails instanceof AccountUserDetails account
                    && sessions.isActive(account.getAccount().getId(),jwtService.extractClaim(jwt,c -> c.get("sid",String.class)))) {
                UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                    userDetails,
                    null,
                    userDetails.getAuthorities()
                );
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
                String hash=jwtService.emailCodeDigest(0,com.learning.carelink.auth.domain.AccountEmailCode.Purpose.LOGIN,"log-user:"+account.getAccount().getId());
                request.setAttribute(com.learning.carelink.common.observability.RequestCorrelationFilter.USER_HASH,hash);
                org.slf4j.MDC.put("userIdHash",hash);
            }
        }
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException | org.springframework.security.core.userdetails.UsernameNotFoundException ex) {
            SecurityContextHolder.clearContext();
            response.setStatus(401);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Your session expired. Please sign in again.\"}");
            return;
        }
        filterChain.doFilter(request,response);
    }
}
