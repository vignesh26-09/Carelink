package com.learning.carelink.auth.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.account.domain.*;
import com.learning.carelink.patient.domain.*;
import com.learning.carelink.common.security.DataCipher;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"carelink.security.mfa.required-roles=DOCTOR,HOSPITAL_ADMIN,PLATFORM_ADMIN",
        "carelink.security.rate-limit.login-per-minute=5"})
@AutoConfigureMockMvc @ActiveProfiles("test") @DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class AuthenticationSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired PatientProfileRepository patients;
    @Autowired PasswordEncoder passwords;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataCipher cipher;
    @Autowired com.learning.carelink.common.config.CarelinkProperties properties;
    @Autowired com.learning.carelink.common.security.JwtService jwt;
    static final String PASSWORD="Security-test-password!";
    static final String COOKIE="carelink_refresh";

    @Test void refreshRotatesAndReuseRevokesTheFamily() throws Exception {
        Account legacy=account("rotation@security.test",Role.PATIENT);
        legacy.setPassword(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(10).encode(PASSWORD));
        accounts.save(legacy);
        var initial=login("rotation@security.test",PASSWORD).andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.containsString("HttpOnly")))
                .andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.containsString("SameSite=Strict")))
                .andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.containsString("Secure")))
                .andExpect(header().string("Content-Security-Policy",org.hamcrest.Matchers.containsString("frame-ancestors 'none'")))
                .andReturn();
        assertThat(accounts.findByEmail(legacy.getEmail()).orElseThrow().getPassword()).startsWith("$2a$12$");
        String first=initial.getResponse().getCookie(COOKIE).getValue();
        String access=body(initial).get("token").asText();
        String family=jwt.extractClaim(access,c->c.get("sid",String.class));
        var config=properties.security().jwt();
        String expired=io.jsonwebtoken.Jwts.builder().subject(legacy.getEmail()).issuer(config.issuer())
                .audience().add(config.audience()).and().header().keyId("carelink-v1").and()
                .claim("sid",family).claim("passwordRevision",legacy.getPasswordRevision())
                .expiration(java.util.Date.from(Instant.now().minusSeconds(2)))
                .signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(com.learning.carelink.common.config.CarelinkProperties.decodeKey(config.secret()))).compact();
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+expired)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/sessions").header("Authorization","Bearer "+access)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(family));
        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE,first))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie(COOKIE,first)).header("X-CareLink-CSRF","1")
                .header("Origin","https://untrusted.example")).andExpect(status().isForbidden());
        var rotated=refresh(first).andExpect(status().isOk()).andReturn();
        String second=rotated.getResponse().getCookie(COOKIE).getValue();
        String next=body(rotated).get("token").asText();
        assertThat(second).isNotEqualTo(first);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash IN (?,?)",Long.class,first,second)).isZero();
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+next)).andExpect(status().isOk());
        String[] segments=next.split("[.]");
        char changed=segments[2].charAt(0)=='A'?'B':'A';
        String tampered=segments[0]+"."+segments[1]+"."+changed+segments[2].substring(1);
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+tampered)).andExpect(status().isUnauthorized());
        refresh(first).andExpect(status().isUnauthorized());
        refresh(second).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+access)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+next)).andExpect(status().isUnauthorized());
    }

    @Test void requiredAuthenticatorAndRecoveryCodesAreSingleUse() throws Exception {
        Account doctor=account("doctor@security.test",Role.DOCTOR);
        JsonNode challenge=body(login(doctor.getEmail(),PASSWORD).andExpect(status().isOk()).andReturn());
        assertThat(challenge.path("token").isNull() || challenge.path("token").isMissingNode()).isTrue();
        String secret=challenge.get("mfaSetupKey").asText();
        String proof=challenge.get("mfaChallenge").asText();
        String code=Totp.code(secret,Instant.now().getEpochSecond()/30);
        var verified=body(verify(proof,code).andExpect(status().isOk()).andReturn());
        assertThat(verified.get("recoveryCodes").size()).isEqualTo(8);
        assertThat(jdbc.queryForObject("SELECT encrypted_secret FROM mfa_credentials WHERE account_id=?",String.class,doctor.getId())).doesNotContain(secret);
        verify(proof,code).andExpect(status().isUnauthorized());
        JsonNode next=body(login(doctor.getEmail(),PASSWORD).andExpect(status().isOk()).andReturn());
        assertThat(next.path("mfaSetupKey").isNull() || next.path("mfaSetupKey").isMissingNode()).isTrue();
        verify(next.get("mfaChallenge").asText(),code).andExpect(status().isUnauthorized());
        String recovery=verified.get("recoveryCodes").get(0).asText();
        verify(next.get("mfaChallenge").asText(),recovery).andExpect(status().isOk());
        JsonNode last=body(login(doctor.getEmail(),PASSWORD).andExpect(status().isOk()).andReturn());
        verify(last.get("mfaChallenge").asText(),recovery).andExpect(status().isUnauthorized());
    }

    @Test void loginThrottlesUnknownAndKnownAccountsAndEncryptsPatientFields(org.springframework.boot.test.system.CapturedOutput output) throws Exception {
        String email="limited@security.test";
        account(email,Role.PATIENT);
        var login=login(email,PASSWORD).andExpect(status().isOk()).andReturn();
        String token=body(login).get("token").asText();
        String allergy="Synthetic allergy marker";
        mvc.perform(put("/api/v1/patient/profile").header("Authorization","Bearer "+token).contentType("application/json")
                .content(json.writeValueAsString(Map.of("fullName","Test patient","bloodGroup","O+","allergies",allergy))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allergies").value(allergy));
        assertThat(jdbc.queryForObject("SELECT allergies FROM patient_profiles p JOIN accounts a ON a.id=p.account_id WHERE a.email=?",String.class,email)).doesNotContain(allergy).startsWith("v1:");
        mvc.perform(get("/api/v1/patient/profile").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.allergies").value(allergy));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log l JOIN accounts a ON a.id=l.actor_id WHERE a.email=? AND action LIKE '%SUCCEEDED'",Long.class,email)).isGreaterThanOrEqualTo(2);
        mvc.perform(multipart("/api/v1/patient/documents").file(new org.springframework.mock.web.MockMultipartFile("file","fake.pdf","application/pdf","not a PDF".getBytes())).param("kind","LAB_REPORT")
                .header("Authorization","Bearer "+token)).andExpect(status().isBadRequest());
        byte[] oversized=new byte[5*1024*1024+1];
        mvc.perform(multipart("/api/v1/patient/documents").file(new org.springframework.mock.web.MockMultipartFile("file","large.pdf","application/pdf",oversized)).param("kind","LAB_REPORT")
                .header("Authorization","Bearer "+token)).andExpect(status().isBadRequest());
        for(int i=0;i<4;i++) login(email,"wrong-password").andExpect(status().isUnauthorized());
        login(email,PASSWORD).andExpect(status().isTooManyRequests());
        for(int i=0;i<5;i++) login("unknown@security.test","wrong-password").andExpect(status().isUnauthorized());
        login("unknown@security.test","wrong-password").andExpect(status().isTooManyRequests());
        assertThat(output.getAll()).doesNotContain(PASSWORD,allergy,token);
        assertThatThrownBy(()->cipher.decrypt(cipher.encrypt("test","one"),"two")).isInstanceOf(IllegalStateException.class);
    }

    private Account account(String email,Role role) {
        Account account=accounts.save(Account.builder().email(email).password(passwords.encode(PASSWORD)).role(role).verified(true).build());
        if(role==Role.PATIENT) patients.save(PatientProfile.builder().account(account).fullName("Test patient").bloodGroup("O+").emergencyContact("1234567890").build());
        return account;
    }
    private ResultActions login(String email,String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").secure(true).contentType("application/json")
                .content(json.writeValueAsString(Map.of("email",email,"password",password))));
    }
    private ResultActions refresh(String value) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").secure(true).cookie(new Cookie(COOKIE,value)).header("X-CareLink-CSRF","1"));
    }
    private ResultActions verify(String proof,String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/mfa/verify").secure(true).contentType("application/json")
                .content(json.writeValueAsString(Map.of("challenge",proof,"code",code))));
    }
    private JsonNode body(MvcResult result) throws Exception { return json.readTree(result.getResponse().getContentAsString()); }
}
