package com.learning.carelink;

import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.auth.domain.AccountEmailCode;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.hospital.domain.Hospital;
import com.learning.carelink.auth.domain.AccountEmailCode.Purpose;
import com.learning.carelink.notification.domain.NotificationTemplate;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.hospital.domain.HospitalRepository;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.JwtService;
import com.learning.carelink.notification.application.AccountMailService;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Properties;
import java.util.Queue;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(properties = {"MAIL_USERNAME=carelink@example.test", "MAIL_PASSWORD=test-only"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegistrationVerificationTest {
    private static final String INITIAL_PASSWORD = "Initial-test-password!";
    private static final String NEW_PASSWORD = "Replacement-test-password!";
    private static final Pattern CODE = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired HospitalRepository hospitals;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtService jwt;
    @Autowired com.learning.carelink.auth.application.SessionService sessions;
    @Autowired AccountMailService mail;
    @MockitoBean JavaMailSender sender;

    @Autowired com.learning.carelink.notification.application.EmailNotifications notifications;
    @Autowired com.learning.carelink.notification.application.NotificationOutboxWorker outbox;
    @Autowired com.learning.carelink.notification.application.RealtimeEvents realtime;
    @Autowired com.learning.carelink.notification.application.EventStreams streams;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;

    private final Queue<MimeMessage> sent = new ArrayDeque<>();

    @BeforeEach void captureMail() {
        when(sender.createMimeMessage()).thenAnswer(call -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(call -> {
            var message = call.<MimeMessage>getArgument(0);
            message.saveChanges();
            sent.add(message);
            return null;
        }).when(sender).send(any(MimeMessage.class));
    }

    @Test void newAccountsNeedEmailVerificationAndStoreOnlyCredentialDigests() throws Exception {
        String email = "new-registration@example.test";
        register("NEW-REGISTRATION@example.test", INITIAL_PASSWORD)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.token").doesNotExist());
        String code = deliveredCode(email);
        Account pending = account(email);
        assertThat(pending.isVerified()).isFalse();
        assertThat(pending.getOtpCode()).matches("[a-f0-9]{64}").isNotEqualTo(code);
        assertThat(pending.getOtpExpiresAt()).isBetween(Instant.now().plusSeconds(590), Instant.now().plusSeconds(600));
        assertThat(pending.getPassword()).isNotEqualTo(INITIAL_PASSWORD);
        assertThat(passwords.matches(INITIAL_PASSWORD, pending.getPassword())).isTrue();
        login(email, INITIAL_PASSWORD).andExpect(status().isForbidden());
        String prematureToken = jwt.generateToken(new AccountUserDetails(pending));
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + prematureToken))
                .andExpect(status().isUnauthorized());

        verifyCode(email, code).andExpect(status().isOk()).andExpect(jsonPath("$.token").doesNotExist());
        Account verified = account(email);
        assertThat(verified.isVerified()).isTrue();
        assertThat(verified.getOtpCode()).isNull();
        assertThat(verified.getOtpExpiresAt()).isNull();
        verifyCode(email, code).andExpect(status().isBadRequest());
        register(email, NEW_PASSWORD).andExpect(status().isBadRequest());
        resend(email).andExpect(status().isAccepted());
        assertThat(sent).isEmpty();
        String patient = "Bearer " + json.readTree(login(email, INITIAL_PASSWORD).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty()).andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(put("/api/profile/patient").header("Authorization", patient).contentType("application/json")
                .content(json.writeValueAsString(Map.of("fullName", "Updated Patient", "bloodGroup", "B+",
                        "emergencyContact", "5551234567")))).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", patient)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Updated Patient")).andExpect(jsonPath("$.bloodGroup").value("B+"));
    }

    @Test void retryUpdatesPendingPasswordAndResendReplacesTheCode() throws Exception {
        String email = "retry-registration@example.test";
        register(email, INITIAL_PASSWORD).andExpect(status().isAccepted());
        String first = deliveredCode(email);
        Long accountId = account(email).getId();

        register(email, NEW_PASSWORD).andExpect(status().isAccepted());
        String second = deliveredCode(email);
        assertThat(second).isNotEqualTo(first);
        assertThat(account(email).getId()).isEqualTo(accountId);
        assertThat(passwords.matches(NEW_PASSWORD, account(email).getPassword())).isTrue();

        resend(email).andExpect(status().isAccepted());
        String newest = deliveredCode(email);
        assertThat(newest).isNotEqualTo(second);
        verifyCode(email, second).andExpect(status().isBadRequest());
        verifyCode(email, newest).andExpect(status().isOk());
        login(email, INITIAL_PASSWORD).andExpect(status().isUnauthorized());
        login(email, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test void expiredCodesAndCodesWithFiveIncorrectGuessesCannotBeUsed() throws Exception {
        String email = "registration-limits@example.test";
        register(email, INITIAL_PASSWORD).andExpect(status().isAccepted());
        String code = deliveredCode(email);
        jdbc.update("update accounts set otp_expires_at = ? where email = ?", Instant.now().minusSeconds(1).atOffset(java.time.ZoneOffset.UTC), email);
        verifyCode(email, code).andExpect(status().isBadRequest());

        resend(email).andExpect(status().isAccepted());
        String freshCode = deliveredCode(email);
        String wrong = freshCode.equals("000000") ? "000001" : "000000";
        for (int attempt = 0; attempt < 5; attempt++) {
            verifyCode(email, wrong).andExpect(status().isBadRequest());
        }
        verifyCode(email, freshCode).andExpect(status().isBadRequest());

        resend(email).andExpect(status().isAccepted());
        deliveredCode(email);
        Account account = account(email);
        jdbc.update("update accounts set otp_code = ? where email = ?",
                jwt.emailCodeDigest(account.getId(), Purpose.REGISTRATION, "000007"), email);
        verifyCode(email, "000007").andExpect(status().isOk());
    }

    @Test void smtpFailureLeavesAnUnverifiedAccountThatCanRequestAnotherCode() throws Exception {
        String email = "registration-smtp-failure@example.test";
        doThrow(new MailSendException("Test SMTP failure")).when(sender).send(any(MimeMessage.class));
        register(email, INITIAL_PASSWORD).andExpect(status().isServiceUnavailable());
        assertThat(account(email).isVerified()).isFalse();
        login(email, INITIAL_PASSWORD).andExpect(status().isForbidden());
        captureMail();
        resend(email).andExpect(status().isAccepted());
        verifyCode(email, deliveredCode(email)).andExpect(status().isOk());
    }

    @Test void clinicApprovalUnlocksTheWorkspaceAndTheDirectory() throws Exception {
        String email = "doctor-applicant@example.invalid";
        Account admin = accounts.save(Account.builder().email("reviewer@example.invalid")
                .password(passwords.encode(INITIAL_PASSWORD)).role(Role.CLINIC_ADMIN).verified(true).build());
        String reviewer = "Bearer " + sessionToken(admin);
        submit("/register-doctor", Map.of("email", email, "password", INITIAL_PASSWORD,
                "fullName", "Doctor Applicant", "specialization", "Cardiology",
                "consultationFee", "900", "yearsOfExperience", "8")).andExpect(status().isAccepted());
        String code = deliveredCode(email);
        String applications = mvc.perform(get("/api/admin/doctor-applications").header("Authorization", reviewer))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].account.verified").value(false))
                .andReturn().getResponse().getContentAsString();
        long profile = json.readTree(applications).get(0).get("id").asLong();
        String approval = "/api/admin/doctor-applications/" + profile + "/approve";
        mvc.perform(post(approval).header("Authorization", reviewer)).andExpect(status().isBadRequest());
        login(email, INITIAL_PASSWORD).andExpect(status().isForbidden());
        verifyCode(email, code).andExpect(status().isOk());
        String loginBody = login(email, INITIAL_PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.emailNotification").value("QUEUED")).andReturn().getResponse().getContentAsString();
        String doctor = "Bearer " + json.readTree(loginBody).get("token").asText();
        mvc.perform(get("/api/auth/me").header("Authorization", doctor)).andExpect(status().isOk())
                .andExpect(jsonPath("$.doctorApproved").value(false))
                .andExpect(jsonPath("$.specialization").value("Cardiology"));
        mvc.perform(get("/api/dashboard").header("Authorization", doctor)).andExpect(status().isForbidden());
        mvc.perform(get("/api/doctors")).andExpect(jsonPath("$[?(@.id == " + profile + ")]").isEmpty());
        mvc.perform(post(approval).header("Authorization", reviewer)).andExpect(status().isNoContent());
        mvc.perform(post(approval).header("Authorization", reviewer)).andExpect(status().isNoContent());
        mvc.perform(get("/api/dashboard").header("Authorization", doctor)).andExpect(status().isOk());
        mvc.perform(get("/api/doctors")).andExpect(jsonPath("$[?(@.id == " + profile + ")]").isNotEmpty());
        assertThat(jdbc.queryForList("select o.template from outbox_events o join accounts a on a.id=o.recipient_id where a.email = ?", String.class, email))
                .containsExactlyInAnyOrder("EMAIL_VERIFIED", "SIGN_IN", "DOCTOR_APPROVED");
        assertThat(jdbc.queryForList("select o.template from outbox_events o join accounts a on a.id=o.recipient_id where a.email = ?", String.class, admin.getEmail()))
                .containsExactlyInAnyOrder("DOCTOR_APPLIED", "SIGN_IN");
    }

    @Test void outboxRetriesAndRecordsDelivery() throws Exception {
        Account recipient=accounts.save(Account.builder().email("outbox@example.invalid").password(passwords.encode(INITIAL_PASSWORD)).verified(true).role(Role.PATIENT).build());
        notifications.enqueue(recipient,NotificationTemplate.APPOINTMENT_BOOKED);
        long id=jdbc.queryForObject("SELECT id FROM outbox_events WHERE recipient_id=?",Long.class,recipient.getId());
        jdbc.update("UPDATE outbox_events SET next_attempt_at=now()-interval '1 day' WHERE id=?",id);
        doThrow(new MailSendException("Synthetic failure")).when(sender).send(any(MimeMessage.class));
        transactions.executeWithoutResult(tx->outbox.deliverOne());
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_events WHERE id=?",String.class,id)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT attempts FROM outbox_events WHERE id=?",Integer.class,id)).isEqualTo(1);
        captureMail();
        jdbc.update("UPDATE outbox_events SET next_attempt_at=now()-interval '1 day' WHERE id=?",id);
        transactions.executeWithoutResult(tx->outbox.deliverOne());
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_events WHERE id=?",String.class,id)).isEqualTo("SENT");
        assertThat(sent.remove().getSubject()).isEqualTo(NotificationTemplate.APPOINTMENT_BOOKED.subject());
    }

    @Test void eventStreamRoutesOnlyToItsRecipient() throws Exception {
        Account recipient=accounts.save(Account.builder().email("stream@example.test").password(passwords.encode(INITIAL_PASSWORD)).verified(true).role(Role.PATIENT).build());
        Account outsider=accounts.save(Account.builder().email("stream-other@example.test").password(passwords.encode(INITIAL_PASSWORD)).verified(true).role(Role.PATIENT).build());
        String token=sessionToken(recipient);
        var result=mvc.perform(get("/api/v1/events").header("Authorization","Bearer "+token)).andExpect(request().asyncStarted()).andReturn();
        realtime.user(outsider.getId(),"private.other");
        realtime.user(recipient.getId(),"appointment.updated");
        streams.dispatch();
        assertThat(result.getResponse().getContentAsString()).contains("appointment.updated").doesNotContain("private.other");
        sessions.logoutAll(new AccountUserDetails(recipient));
        streams.dispatch();
        mvc.perform(asyncDispatch(result)).andExpect(status().isOk());
    }

    @Test void gmailSendsTheAppointmentNoticeAsPlainText() throws Exception {
        String recipient = "booking-notice@example.invalid";
        NotificationTemplate event = NotificationTemplate.APPOINTMENT_BOOKED;
        assertThat(mail.sendNotice(recipient, event.subject(), event.message())).isTrue();
        MimeMessage message = sent.remove();
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo(recipient);
        assertThat(message.getSubject()).isEqualTo("CareLink: Appointment booked");
        assertThat(message.isMimeType("text/plain")).isTrue();
        assertThat(message.getContent().toString()).contains("Sign in to CareLink for details.");
    }

    @Test void hospitalAdminsOnlySeeAndApproveTheirOwnApplicationsAndCertificates() throws Exception {
        String hospital = "registration-test-hospital";
        String otherHospital = "registration-test-other";
        hospitals.save(new Hospital(hospital, "Test Hospital", "Test City", "General Care"));
        hospitals.save(new Hospital(otherHospital, "Other Hospital", "Test City", "General Care"));
        String reviewer = reviewer("hospital-reviewer@example.test", hospital, false);
        String outsider = reviewer("other-reviewer@example.test", otherHospital, false);
        String owner = reviewer("approval-master@example.test", null, true);
        mvc.perform(put("/api/profile/administrator").header("Authorization", reviewer).contentType("application/json")
                .content(json.writeValueAsString(Map.of("fullName", "Hospital Reviewer",
                        "contactNumber", "5551234567", "qualification", "Test qualification"))))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", reviewer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Hospital Reviewer"))
                .andExpect(jsonPath("$.contactNumber").value("5551234567"))
                .andExpect(jsonPath("$.qualification").value("Test qualification"));
        mvc.perform(get("/api/auth/me").header("Authorization", outsider)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Clinic administrator"));
        mvc.perform(get("/api/admin/accounts").header("Authorization", owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].contactNumber").isEmpty());
        String email = "hospital-doctor@example.test";
        submit("/register-doctor", Map.of("email", email, "password", INITIAL_PASSWORD, "hospitalId", hospital,
                "fullName", "Hospital Doctor", "specialization", "Cardiology",
                "consultationFee", "900", "yearsOfExperience", "8")).andExpect(status().isAccepted());
        verifyCode(email, deliveredCode(email)).andExpect(status().isOk());
        String doctor = "Bearer " + sessionToken(account(email));
        byte[] certificate = "%PDF-1.4 test fixture".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var upload = new MockMultipartFile("file", "fixture.pdf", "application/pdf", certificate);
        mvc.perform(multipart(HttpMethod.PUT, "/api/profile/doctor/certificate").file(upload).header("Authorization", doctor))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", doctor)).andExpect(status().isOk())
                .andExpect(jsonPath("$.certificateUploaded").value(true));
        String base = "/api/admin/doctor-applications";
        String response = mvc.perform(get(base).header("Authorization", reviewer)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].certificateUploaded").value(true)).andReturn().getResponse().getContentAsString();
        long profile = json.readTree(response).get(0).get("id").asLong();
        mvc.perform(get(base + "/count").header("Authorization", reviewer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingApprovals").value(1));
        mvc.perform(get(base + "/count").header("Authorization", outsider)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingApprovals").value(0));
        mvc.perform(get(base).header("Authorization", outsider)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(base + "/" + profile + "/certificate").header("Authorization", outsider)).andExpect(status().isForbidden());
        mvc.perform(get(base + "/" + profile + "/certificate").header("Authorization", reviewer))
                .andExpect(status().isOk()).andExpect(content().bytes(certificate));
        mvc.perform(get("/api/appointments").header("Authorization", reviewer)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(post(base + "/" + profile + "/approve").header("Authorization", outsider)).andExpect(status().isForbidden());
        mvc.perform(post(base + "/" + profile + "/approve").header("Authorization", owner)).andExpect(status().isForbidden());
        mvc.perform(post(base + "/" + profile + "/approve").header("Authorization", reviewer)).andExpect(status().isNoContent());
        mvc.perform(get(base + "/count").header("Authorization", reviewer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingApprovals").value(0));
        assertThat(jdbc.queryForObject("select approved_by_account_id from doctor_profiles where id = ?", Long.class, profile))
                .isEqualTo(account("hospital-reviewer@example.test").getId());
    }

    private String sessionToken(Account account) {
        var proof=com.learning.carelink.auth.api.AuthResponseDto.builder().email(account.getEmail())
                .token(jwt.generateToken(new AccountUserDetails(account))).build();
        return sessions.begin(proof,new com.learning.carelink.auth.application.SessionService.Client("test",null)).response().getToken();
    }

    private String reviewer(String email, String hospitalId, boolean master) {
        var account = accounts.save(Account.builder().email(email).password(passwords.encode(INITIAL_PASSWORD))
                .verified(true).role(Role.CLINIC_ADMIN).hospitalId(hospitalId).masterAdmin(master).build());
        return "Bearer " + sessionToken(account);
    }

    private String deliveredCode(String email) throws Exception {
        MimeMessage message = sent.remove();
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo(email);
        assertThat(message.getSubject()).isEqualTo("Your CareLink registration code");
        Multipart parts = (Multipart) message.getContent();
        while (parts.getBodyPart(0).getContent() instanceof Multipart nested) parts = nested;
        String plainText = (String) parts.getBodyPart(0).getContent();
        String html = (String) parts.getBodyPart(1).getContent();
        var match = CODE.matcher(plainText);
        assertThat(match.find()).isTrue();
        assertThat(plainText).startsWith(match.group()).contains("email verification screen", "expires in 10 minutes");
        assertThat(html).contains("<strong>" + match.group() + "</strong>", "email verification screen", "expires in 10 minutes");
        return match.group();
    }

    private Account account(String email) {
        return accounts.findByEmail(email).orElseThrow();
    }

    private ResultActions register(String email, String password) throws Exception {
        return submit("/register", Map.of("email", email, "password", password, "fullName", "Test Patient",
                "bloodGroup", "O+", "emergencyContact", "0000000000"));
    }

    private ResultActions verifyCode(String email, String otp) throws Exception {
        return submit("/verify-otp", Map.of("email", email, "otp", otp));
    }

    private ResultActions resend(String email) throws Exception {
        return submit("/resend-otp", Map.of("email", email));
    }

    private ResultActions login(String email, String password) throws Exception {
        return submit("/login", Map.of("email", email, "password", password));
    }

    private ResultActions submit(String path, Map<String, String> payload) throws Exception {
        return mvc.perform(post("/api/auth" + path).contentType("application/json").content(json.writeValueAsString(payload)));
    }
}
