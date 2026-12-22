package com.learning.carelink.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.doctor.domain.DoctorProfileRepository;
import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.patient.domain.PatientProfileRepository;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthorizationMatrixTest {
    private static final String PASSWORD = "Matrix-test-password-2026!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired PatientProfileRepository patients;
    @Autowired DoctorProfileRepository doctors;
    @Autowired PasswordEncoder encoder;

    private String hash;
    private String patientToken;
    private String doctorToken;
    private String staffToken;
    private String hospitalAdminToken;
    private String platformAdminToken;

    @BeforeEach
    void setup() throws Exception {
        hash = encoder.encode(PASSWORD);
        var patient = accounts.save(Account.builder()
            .email("patient@matrix.test").password(hash).role(Role.PATIENT).verified(true).build());
        patients.save(PatientProfile.builder()
            .account(patient).fullName("Matrix Patient").bloodGroup("O+").emergencyContact("0000000000").build());

        var doctor = accounts.save(Account.builder()
            .email("doctor@matrix.test").password(hash).role(Role.DOCTOR).verified(true)
            .hospitalId("harbor").doctorApproved(true).build());
        doctors.save(DoctorProfile.builder()
            .account(doctor).fullName("Matrix Doctor").specialization("General medicine")
            .consultationFee(new BigDecimal("500")).yearsOfExperience(6).build());

        accounts.save(Account.builder()
            .email("staff@matrix.test").password(hash).role(Role.STAFF).verified(true)
            .hospitalId("harbor").build());
        accounts.save(Account.builder()
            .email("admin@matrix.test").password(hash).role(Role.CLINIC_ADMIN).verified(true)
            .hospitalId("harbor").build());
        accounts.save(Account.builder()
            .email("owner@matrix.test").password(hash).role(Role.CLINIC_ADMIN).verified(true)
            .masterAdmin(true).build());

        patientToken = login("patient@matrix.test");
        doctorToken = login("doctor@matrix.test");
        staffToken = login("staff@matrix.test");
        hospitalAdminToken = login("admin@matrix.test");
        platformAdminToken = login("owner@matrix.test");
    }

    private String login(String email) throws Exception {
        var result = mvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        return json.readTree(result).get("token").asText();
    }

    @Test
    void enforcesRoleMatrixAcrossSensitiveEndpoints() throws Exception {
        // Platform administrator management is restricted to PLATFORM_ADMIN (MASTER_ADMIN).
        for (String token : new String[]{patientToken, doctorToken, staffToken, hospitalAdminToken}) {
            mvc.perform(get("/api/v1/platform/administrators").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/platform/administrators").header("Authorization", "Bearer " + platformAdminToken))
            .andExpect(status().isOk());

        // Staff management is restricted to HOSPITAL_ADMIN.
        for (String token : new String[]{patientToken, doctorToken, staffToken}) {
            mvc.perform(get("/api/v1/admin/staff").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/admin/staff").header("Authorization", "Bearer " + hospitalAdminToken))
            .andExpect(status().isOk());

        // Walk-in slot lookup is restricted to STAFF.
        for (String token : new String[]{patientToken, doctorToken, hospitalAdminToken, platformAdminToken}) {
            mvc.perform(get("/api/v1/staff/slots")
                    .param("doctorId", "00000000-0000-0000-0000-000000000001")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }

        // Doctor applications queue is restricted to hospital/platform admins.
        for (String token : new String[]{patientToken, doctorToken, staffToken}) {
            mvc.perform(get("/api/admin/doctor-applications").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/admin/doctor-applications").header("Authorization", "Bearer " + hospitalAdminToken))
            .andExpect(status().isOk());

        // Platform admin accounts endpoint requires MASTER_ADMIN.
        for (String token : new String[]{patientToken, doctorToken, staffToken, hospitalAdminToken}) {
            mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + platformAdminToken))
            .andExpect(status().isOk());

        // Unauthenticated requests are rejected with 401.
        mvc.perform(get("/api/v1/platform/administrators")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/staff")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/staff/slots").param("doctorId", "00000000-0000-0000-0000-000000000001")).andExpect(status().isUnauthorized());
    }
}
