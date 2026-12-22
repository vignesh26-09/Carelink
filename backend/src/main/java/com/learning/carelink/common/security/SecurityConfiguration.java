package com.learning.carelink.common.security;

import com.learning.carelink.common.config.CarelinkProperties;

import org.springframework.http.HttpMethod;
import com.learning.carelink.auth.api.GoogleSignInController;
import com.learning.carelink.common.security.JwtFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;


@Configuration
@EnableWebSecurity
@EnableMethodSecurity // Exact required annotations applied
@RequiredArgsConstructor
public class SecurityConfiguration {

    private final JwtFilter jwtFilter;
    private final GoogleSignInController google;

    private final CarelinkProperties properties;
    private final com.learning.carelink.common.observability.MetricsAccess metricsAccess;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable()) // Cookie endpoints enforce a custom CSRF header and an explicit Origin allow-list.
                .headers(headers -> headers
                    .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self' data: blob: https:; connect-src 'self'; worker-src 'self' blob:; frame-ancestors 'none'; object-src 'none'; base-uri 'self'"))
                    .referrerPolicy(policy -> policy.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                    .permissionsPolicyHeader(policy -> policy.policy("camera=(), microphone=(), geolocation=()")))
                .cors(cors -> cors.configurationSource(corsConfigurationSource())) // Binds CORS bean
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC).permitAll()
                        .requestMatchers(PublicEndpoints::matches).permitAll()
                        .requestMatchers(HttpMethod.GET, "/oauth2/authorization/google", "/login/oauth2/code/google").permitAll()
                        .requestMatchers(HttpMethod.GET,"/actuator/prometheus").access((authentication,context)->new org.springframework.security.authorization.AuthorizationDecision(metricsAccess.allowed(context.getRequest())))
                        .requestMatchers("/actuator/prometheus", "/actuator/info").denyAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers(HttpMethod.GET, "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/signin", "/signin/**", "/register", "/register/**", "/doctor/apply", "/doctor/approval", "/verify-email", "/forgot-password", "/mfa", "/recovery-codes", "/hospitals", "/hospitals/**", "/doctors", "/doctors/**", "/book/**", "/workspace", "/workspace/**", "/terms","/privacy","/not-found").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me", "/api/v1/auth/me").authenticated()
                        .requestMatchers("/api/profile/administrator").hasAnyRole("CLINIC_ADMIN", "HOSPITAL_ADMIN")
                        .requestMatchers("/api/profile/**").hasAnyRole("PATIENT", "DOCTOR", "PENDING_DOCTOR")
                        .requestMatchers("/api/admin/doctor-applications/**").hasAnyRole("CLINIC_ADMIN", "HOSPITAL_ADMIN")
                        .requestMatchers("/api/v1/doctor/profile").hasAnyRole("DOCTOR","PENDING_DOCTOR")
                        .requestMatchers(HttpMethod.POST,"/api/v1/doctor/memberships").hasAnyRole("DOCTOR","PENDING_DOCTOR")
                        .requestMatchers(HttpMethod.GET,"/api/v1/doctor/memberships").hasAnyRole("DOCTOR","PENDING_DOCTOR")
                        .requestMatchers("/api/v1/auth/**", "/api/v1/notifications/**", "/api/v1/events").authenticated()
                        .requestMatchers("/api/**").hasAnyRole("PATIENT", "DOCTOR", "CLINIC_ADMIN", "HOSPITAL_ADMIN", "STAFF")
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) -> {
                            response.setStatus(401);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"error\":\"Please sign in to continue.\"}");
                        })
                        .accessDeniedHandler((request, response, ex) -> {
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"error\":\"Your account cannot perform this action.\"}");
                        }))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS) // STATELESS CONFIG
                )
                // Places your custom extraction filter ahead of standard form processing
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        if (!properties.security().google().clientId().isBlank() && !properties.security().google().clientSecret().isBlank()) {
            var registration = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId(properties.security().google().clientId().strip()).clientSecret(properties.security().google().clientSecret().strip())
                    .redirectUri(google.callbackUrl()).issuerUri("https://accounts.google.com")
                    .scope("openid", "email").build();
            var clients = new InMemoryClientRegistrationRepository(registration);
            var authorization = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
            authorization.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
            var oidcUsers = new OidcUserService();
            // The sign-in controller uses only the claims in Google's validated ID token.
            oidcUsers.setRetrieveUserInfo(request -> false);
            http.oauth2Login(login -> login.loginPage("/")
                    .clientRegistrationRepository(clients)
                    .authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
                    .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(authorization))
                    .userInfoEndpoint(endpoint -> endpoint.oidcUserService(oidcUsers))
                    .successHandler((request, response, authentication) -> {
                        if (authentication.getPrincipal() instanceof OidcUser user) google.finish(request, response, user);
                        else google.fail(request, response);
                    })
                    .failureHandler((request, response, failure) -> google.fail(request, response)));
        }

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() { // Checked explicitly by runtime string name
        CorsConfiguration configuration = new CorsConfiguration();

        // Apply exact allowed whitelist mappings
        configuration
                .setAllowedOrigins(properties.security().cors().allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With", "Accept", "X-CareLink-CSRF", "Idempotency-Key", "If-None-Match", "Last-Event-ID"));
        configuration.setAllowCredentials(true);
        configuration.setExposedHeaders(List.of("ETag","X-Request-Id"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
