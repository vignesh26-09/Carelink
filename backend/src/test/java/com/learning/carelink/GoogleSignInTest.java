package com.learning.carelink;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.auth.api.GoogleSignInController;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.account.domain.AccountRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(properties = {"GOOGLE_CLIENT_ID=carelink-test.apps.googleusercontent.com", "GOOGLE_CLIENT_SECRET=test-only"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GoogleSignInTest {
    @Autowired MockMvc mvc;
    @Autowired GoogleSignInController google;
    @Autowired AccountRepository accounts;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;

    @Test void startsAStatefulOpenIdFlowWithPkce() throws Exception {
        mvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", containsString("https://accounts.google.com/o/oauth2/v2/auth?")))
                .andExpect(header().string("Location", containsString("carelink-test.apps.googleusercontent.com")))
                .andExpect(header().string("Location", containsString("state=")))
                .andExpect(header().string("Location", containsString("nonce=")))
                .andExpect(header().string("Location", containsString("code_challenge_method=S256")));
        mvc.perform(get("/login/oauth2/code/google").param("code", "invalid").param("state", "invalid"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", containsString("carelink-google-sign-in=failed")));
    }

    @Test void linksAVerifiedDoctorAndRetainsApprovalRestrictions() throws Exception {
        String email = "carelink-google-doctor-fixture@gmail.com";
        account(email, true);
        Handoff handoff = callback(email, "google-doctor-1", true);
        exchange(new MockHttpSession(), handoff.proof()).andExpect(status().isBadRequest());
        exchange(handoff.session(), "0".repeat(64)).andExpect(status().isBadRequest());
        String body = exchange(handoff.session(), handoff.proof()).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DOCTOR"))
                .andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + json.readTree(body).get("token").asText();
        mvc.perform(get("/api/dashboard").header("Authorization", bearer)).andExpect(status().isForbidden());
        exchange(handoff.session(), handoff.proof()).andExpect(status().isBadRequest());
        assertThat(accounts.findByEmail(email).orElseThrow().getGoogleSubject()).isEqualTo("google-doctor-1");
        Handoff differentSubject = callback(email, "different-google-subject", true);
        exchange(differentSubject.session(), differentSubject.proof()).andExpect(status().isForbidden());
    }

    @Test void refusesUnverifiedAndNonAuthoritativeAccounts() throws Exception {
        String unverified = "carelink-google-pending-fixture@gmail.com";
        account(unverified, false);
        String nonAuthoritative = "google-fixture@example.test";
        account(nonAuthoritative, true);
        for (String email : List.of(unverified, nonAuthoritative)) {
            Handoff handoff = callback(email, "unlinked", true);
            exchange(handoff.session(), handoff.proof()).andExpect(status().isForbidden());
        }
    }

    @Test void createsAPatientOnlyAfterValidProfileSubmissionForTheVerifiedGoogleEmail() throws Exception {
        String email = "carelink-google-onboarding-fixture@gmail.com";
        Handoff handoff = callback(email, "google-patient-onboarding", true);
        profile(handoff.session(), handoff.proof(), "+91 9876543210").andExpect(status().isBadRequest());
        exchange(handoff.session(), handoff.proof()).andExpect(status().isOk())
                .andExpect(jsonPath("$.profileRequired").value(true))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.token").doesNotExist());
        assertThat(accounts.existsByEmail(email)).isFalse();
        profile(new MockHttpSession(), handoff.proof(), "+91 9876543210").andExpect(status().isBadRequest());
        profile(handoff.session(), handoff.proof(), "invalid").andExpect(status().isBadRequest());
        String body = profile(handoff.session(), handoff.proof(), "+91 9876543210").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PATIENT")).andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + json.readTree(body).get("token").asText();
        mvc.perform(get("/api/auth/me").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.fullName").value("Test Patient"))
                .andExpect(jsonPath("$.bloodGroup").value("O+"))
                .andExpect(jsonPath("$.emergencyContact").value("+91 9876543210"));
        assertThat(accounts.findByEmail(email).orElseThrow().isVerified()).isTrue();
        profile(handoff.session(), handoff.proof(), "+91 9876543210").andExpect(status().isBadRequest());
        Handoff returning = callback(email, "google-patient-onboarding", true);
        exchange(returning.session(), returning.proof()).andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString());
    }

    private void account(String email, boolean verified) {
        accounts.save(Account.builder().email(email).role(Role.DOCTOR).verified(verified).doctorApproved(false)
                .password(passwords.encode("test-only-password")).build());
    }

    private Handoff callback(String email, String subject, boolean verified) throws Exception {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        Instant now = Instant.now();
        var token = new OidcIdToken("verified-by-provider-in-fixture", now, now.plusSeconds(60),
                Map.of("sub", subject, "email", email, "email_verified", verified));
        google.finish(request, response, new DefaultOidcUser(List.of(), token));
        String redirect = response.getRedirectedUrl();
        assertThat(redirect).contains("#carelink-google-sign-in=");
        return new Handoff((MockHttpSession) request.getSession(false), redirect.substring(redirect.lastIndexOf('=') + 1));
    }

    private ResultActions exchange(MockHttpSession session, String proof) throws Exception {
        return mvc.perform(post("/api/auth/google/exchange").session(session).contentType("application/json")
                .content(json.writeValueAsString(Map.of("proof", proof))));
    }

    private ResultActions profile(MockHttpSession session, String proof, String phone) throws Exception {
        return mvc.perform(post("/api/auth/google/complete-profile").session(session).contentType("application/json")
                .content(json.writeValueAsString(Map.of("proof", proof, "fullName", "Test Patient",
                        "bloodGroup", "O+", "emergencyContact", phone, "email", "ignored@example.test"))));
    }

    private record Handoff(MockHttpSession session, String proof) {}
}
