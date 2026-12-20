package com.learning.carelink;

import com.learning.carelink.auth.domain.AccountEmailCode;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.auth.domain.AccountEmailCode.Purpose;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.notification.application.AccountMailService;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmailCodeTest {
    private static final String OLD_PASSWORD = "Original-test-password!";
    private static final String NEW_PASSWORD = "Replacement-test-password!";
    private static final String CODES = "/api/auth/email-code/";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired AccountRepository accounts;
    @MockitoBean AccountMailService mail;

    @BeforeEach void configureMail() {
        when(mail.isConfigured()).thenReturn(true);
    }

    @Test void emailLoginAndPasswordResetRequireSeparateSingleUseCodes() throws Exception {
        String email = "email-flow@example.test";
        String oldToken = register(email);
        String loginCode = requestCode(email, Purpose.LOGIN);
        String digest = jdbc.queryForObject("select digest from account_email_codes where purpose = 'LOGIN' and account_id = (select id from accounts where email = ?)", String.class, email);
        assertThat(digest).matches("[a-f0-9]{64}").isNotEqualTo(loginCode);

        String resetCode = requestCode(email, Purpose.RESET);
        String wrongResetCode = resetCode.equals(loginCode) ? differentCode(resetCode) : loginCode;
        reset(email, wrongResetCode, NEW_PASSWORD).andExpect(status().isBadRequest());
        String codeToken = token(submit(CODES + "login/verify", Map.of("email", email, "code", loginCode))
                .andExpect(status().isOk()));
        submit(CODES + "login/verify", Map.of("email", email, "code", loginCode)).andExpect(status().isBadRequest());

        reset(email, resetCode, NEW_PASSWORD).andExpect(status().isNoContent());
        reset(email, resetCode, OLD_PASSWORD).andExpect(status().isBadRequest());
        String hash = jdbc.queryForObject("select password_hash from accounts where email = ?", String.class, email);
        assertThat(passwords.matches(NEW_PASSWORD, hash)).isTrue();
        assertThat(passwords.matches(OLD_PASSWORD, hash)).isFalse();

        passwordLogin(email, OLD_PASSWORD).andExpect(status().isUnauthorized());
        String newToken = token(passwordLogin(email, NEW_PASSWORD).andExpect(status().isOk()));
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + codeToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + newToken)).andExpect(status().isOk());
    }

    @Test void emailLinkIsSingleUseAndConsumesTheBackupCode() throws Exception {
        String email = "email-link@example.test";
        register(email);
        var delivered = new LinkedBlockingQueue<java.util.List<String>>();
        doAnswer(call -> {
            delivered.add(java.util.List.of(call.getArgument(2), call.getArgument(3)));
            return null;
        }).when(mail).sendCode(eq(email), eq(Purpose.LOGIN), anyString(), anyString());

        submit(CODES + "login/request", Map.of("email", email)).andExpect(status().isAccepted());
        var proof = delivered.poll(5, TimeUnit.SECONDS);
        assertThat(proof).isNotNull();
        assertThat(proof.get(1)).matches("[a-f0-9]{64}");
        var payload = Map.of("email", email, "token", proof.get(1));
        submit(CODES + "login/link", payload).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        submit(CODES + "login/link", payload).andExpect(status().isBadRequest());
        submit(CODES + "login/verify", Map.of("email", email, "code", proof.get(0))).andExpect(status().isBadRequest());
    }

    @Test void requestsAreThrottledAndCodesExpireOrLockAfterFiveFailures() throws Exception {
        String email = "email-limits@example.test";
        register(email);
        String code = requestCode(email, Purpose.RESET);
        submit(CODES + "reset/request", Map.of("email", email)).andExpect(status().isAccepted());
        verify(mail, after(300).times(1)).sendCode(eq(email), eq(Purpose.RESET), anyString(), isNull());

        for (int attempt = 0; attempt < 5; attempt++) {
            reset(email, differentCode(code), NEW_PASSWORD).andExpect(status().isBadRequest());
        }
        reset(email, code, NEW_PASSWORD).andExpect(status().isBadRequest());
        jdbc.update("update account_email_codes set issued_at = ? where account_id = (select id from accounts where email = ?)",
                Instant.now().minusSeconds(61).atOffset(java.time.ZoneOffset.UTC), email);
        String replacement = requestCode(email, Purpose.RESET);
        jdbc.update("update account_email_codes set issued_at = ? where account_id = (select id from accounts where email = ?)",
                Instant.now().minusSeconds(601).atOffset(java.time.ZoneOffset.UTC), email);
        reset(email, replacement, NEW_PASSWORD).andExpect(status().isBadRequest());

        submit(CODES + "login/request", Map.of("email", "missing@example.test")).andExpect(status().isAccepted());
        verify(mail, after(300).never()).sendCode(eq("missing@example.test"), any(), anyString(), nullable(String.class));
    }

    @Test void disabledMailReturnsAnAvailabilityError() throws Exception {
        when(mail.isConfigured()).thenReturn(false);
        submit(CODES + "login/request", Map.of("email", "missing@example.test"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Email codes are currently unavailable."));
    }

    private String register(String email) throws Exception {
        accounts.save(Account.builder().email(email).password(passwords.encode(OLD_PASSWORD))
                .role(Role.PATIENT).verified(true).build());
        return token(passwordLogin(email, OLD_PASSWORD).andExpect(status().isOk()));
    }

    private String requestCode(String email, Purpose purpose) throws Exception {
        var delivered = new LinkedBlockingQueue<String>();
        doAnswer(call -> {
            delivered.add(call.getArgument(2));
            return null;
        }).when(mail).sendCode(eq(email), eq(purpose), anyString(), nullable(String.class));
        submit(CODES + purpose.name().toLowerCase(java.util.Locale.ROOT) + "/request", Map.of("email", email))
                .andExpect(status().isAccepted());
        String code = delivered.poll(5, TimeUnit.SECONDS);
        assertThat(code).matches("[0-9]{6}");
        return code;
    }

    private String differentCode(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }

    private ResultActions passwordLogin(String email, String password) throws Exception {
        return submit("/api/auth/login", Map.of("email", email, "password", password));
    }

    private ResultActions reset(String email, String code, String password) throws Exception {
        return submit(CODES + "reset/verify", Map.of("email", email, "code", code, "password", password));
    }

    private ResultActions submit(String url, Map<String, String> payload) throws Exception {
        return mvc.perform(post(url).contentType("application/json").content(json.writeValueAsString(payload)));
    }

    private String token(ResultActions response) throws Exception {
        return json.readTree(response.andReturn().getResponse().getContentAsString()).get("token").asText();
    }
}
