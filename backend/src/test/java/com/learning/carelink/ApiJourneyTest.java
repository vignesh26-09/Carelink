package com.learning.carelink;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.entity.*;
import com.learning.carelink.enums.Role;
import com.learning.carelink.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class ApiJourneyTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired PatientProfileRepository patients;
    @Autowired DoctorProfileRepository doctors;
    @Autowired AvailabilitySlotRepository slots;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    static final String PASSWORD = "Test-only-password-2026!";
    DoctorProfile doctor;
    String docToken, patientToken, adminToken;
    @BeforeEach void setup() throws Exception {
        Account doc=accounts.save(Account.builder().email("doctor@journey.test").password(encoder.encode(PASSWORD)).role(Role.DOCTOR).verified(true).build());
        doctor=doctors.save(DoctorProfile.builder().account(doc).fullName("Test Doctor").specialization("General medicine").consultationFee(new BigDecimal("800")).yearsOfExperience(10).build());
        accounts.save(Account.builder().email("admin@journey.test").password(encoder.encode(PASSWORD)).role(Role.CLINIC_ADMIN).verified(true).build());
        docToken=login("doctor@journey.test"); adminToken=login("admin@journey.test");
        patientToken=register("patient@journey.test");
    }
    String register(String email) throws Exception {
        Account account = accounts.save(Account.builder().email(email).password(encoder.encode(PASSWORD))
                .role(Role.PATIENT).verified(true).build());
        patients.save(PatientProfile.builder().account(account).fullName("Test Patient").bloodGroup("O+")
                .emergencyContact("0000000000").build());
        return login(email);
    }
    String login(String email) throws Exception {
        return result(mvc.perform(post("/api/auth/login").contentType("application/json").content(json.writeValueAsString(Map.of("email",email,"password",PASSWORD))))
            .andExpect(status().isOk())).get("token").asText();
    }
    JsonNode result(ResultActions request) throws Exception { return json.readTree(request.andReturn().getResponse().getContentAsString()); }
    long createSlot(int hours) throws Exception {
        LocalDateTime start=LocalDateTime.now().plusDays(2).withHour(hours).withMinute(0).withSecond(0).withNano(0);
        mvc.perform(post("/api/schedule/slots").header("Authorization","Bearer "+docToken)
            .param("start",start.toString()).param("end",start.plusMinutes(30).toString())).andExpect(status().isOk());
        return result(mvc.perform(get("/api/schedule/my").header("Authorization","Bearer "+docToken)).andExpect(status().isOk()))
            .get(slots.findByDoctorId(doctor.getId()).size()-1).get("id").asLong();
    }
    long book(long slot, String token) throws Exception {
        return result(mvc.perform(post("/api/appointments/book").header("Authorization","Bearer "+token).contentType("application/json")
            .content(json.writeValueAsString(Map.of("slotId",slot,"reasonForVisit","Synthetic test visit")))).andExpect(status().isOk())).get("id").asLong();
    }
    @Test void fullConsultationJourney() throws Exception {
        long slot=createSlot(9);
        String availability = "/api/schedule/slots/" + doctor.getId();
        mvc.perform(get(availability)).andExpect(status().isUnauthorized());
        mvc.perform(get(availability).header("Authorization", "Bearer " + docToken)).andExpect(status().isForbidden());
        mvc.perform(get(availability).header("Authorization", "Bearer " + adminToken)).andExpect(status().isForbidden());
        mvc.perform(get(availability).header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].booked").value(false));
        long appointment=book(slot,patientToken);
        mvc.perform(get("/api/appointments/my").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("PENDING"));
        mvc.perform(get("/api/appointments/my").header("Authorization","Bearer "+docToken)).andExpect(status().isOk()).andExpect(jsonPath("$[0].patient.fullName").value("Test Patient"));
        mvc.perform(post("/api/consultations/"+appointment+"/approve").header("Authorization","Bearer "+docToken)).andExpect(status().isOk());
        mvc.perform(post("/api/consultations/"+appointment+"/start").header("Authorization","Bearer "+docToken)).andExpect(status().isOk());
        mvc.perform(post("/api/consultations/"+appointment+"/finalize").header("Authorization","Bearer "+docToken)
            .param("diagnosis","Synthetic test completed").param("medicationsJson","[]")).andExpect(status().isOk());
        mvc.perform(get("/api/appointments/my").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].status").value("COMPLETED")).andExpect(jsonPath("$[0].diagnosis").value("Synthetic test completed"))
            .andExpect(jsonPath("$[0].patient.account.password").doesNotExist());
        mvc.perform(put("/api/appointments/cancel/"+appointment).header("Authorization","Bearer "+patientToken)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/appointments").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk());
        mvc.perform(get("/api/patients").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk());

        long repeatVisit = book(createSlot(10), patientToken);
        jdbc.update("update appointments set status = 'COMPLETED' where id = ?", repeatVisit);
        book(createSlot(11), patientToken);
        mvc.perform(get("/api/public/impact")).andExpect(status().isOk())
                .andExpect(jsonPath("$.patientsConsulted").value(1))
                .andExpect(jsonPath("$.completedConsultations").value(2));
    }

    @Test void appointmentQueuesAMessageForBothAccountHolders() throws Exception {
        Account recipient = accounts.save(Account.builder().email("doctor@example.invalid")
                .password(encoder.encode(PASSWORD)).role(Role.DOCTOR).verified(true).build());
        doctor = doctors.save(DoctorProfile.builder().account(recipient).fullName("Notification Doctor")
                .specialization("General medicine").consultationFee(new BigDecimal("800")).yearsOfExperience(10).build());
        docToken = login(recipient.getEmail());
        book(createSlot(9), register("patient@example.invalid"));
        assertThat(jdbc.queryForList("select recipient from pending_emails where event = 'APPOINTMENT_BOOKED'", String.class))
                .containsExactlyInAnyOrder("doctor@example.invalid", "patient@example.invalid");
    }

    @Test void onlyTheOwnerCanManageAdministratorsAndDeactivationRevokesAccess() throws Exception {
        String ownerEmail = "owner@journey.test";
        accounts.save(Account.builder().email(ownerEmail).password(encoder.encode(PASSWORD))
                .role(Role.CLINIC_ADMIN).verified(true).masterAdmin(true).build());
        String owner = "Bearer " + login(ownerEmail);
        String email = "new-admin@journey.test";
        String payload = json.writeValueAsString(Map.of("email", email, "password", PASSWORD));
        mvc.perform(post("/api/admin/accounts").header("Authorization", "Bearer " + adminToken)
                .contentType("application/json").content(payload)).andExpect(status().isForbidden());
        long adminId = result(mvc.perform(post("/api/admin/accounts").header("Authorization", owner)
                .contentType("application/json").content(payload)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.masterAdmin").value(false)).andExpect(jsonPath("$.password").doesNotExist()))
                .get("id").asLong();
        mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/accounts").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email == '" + email + "')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.email == '" + ownerEmail + "')]").isEmpty());
        String createdAdmin = "Bearer " + login(email);
        String path = "/api/admin/accounts/" + adminId;
        mvc.perform(patch(path).header("Authorization", owner).contentType("application/json")
                .content("{\"active\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/auth/me").header("Authorization", createdAdmin)).andExpect(status().isUnauthorized());
        mvc.perform(patch(path).header("Authorization", owner).contentType("application/json")
                .content("{\"active\":true}")).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        mvc.perform(get("/api/auth/me").header("Authorization", createdAdmin)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + login(email))).andExpect(status().isOk());
    }
    long inProgress() throws Exception {
        long id=book(createSlot(14),patientToken);
        mvc.perform(post("/api/consultations/"+id+"/approve").header("Authorization","Bearer "+docToken)).andExpect(status().isOk());
        mvc.perform(post("/api/consultations/"+id+"/start").header("Authorization","Bearer "+docToken)).andExpect(status().isOk());
        return id;
    }
    String plan(boolean referral) throws Exception {
        return json.writeValueAsString(Map.of("diagnosis","Synthetic care plan","outcome","FOLLOW_UP",
            "inPersonRequired",referral,"referralNote",referral?"Attend an in-person assessment.":"",
            "medicines",referral?java.util.List.of():java.util.List.of(Map.of("name","Test medicine","instructions","Test instructions only","quantity",2,"unitPrice",new BigDecimal("25.50"),
                "morningDose","test morning", "nightDose","test night", "mealTiming","AFTER_MEAL"))));
    }
    @Test void invoiceAcceptanceDemoPaymentAndTotalsAreProtected() throws Exception {
        long id=inProgress();
        mvc.perform(post("/api/consultations/"+id+"/care-plan").header("Authorization","Bearer "+patientToken)
            .contentType("application/json").content(plan(false))).andExpect(status().isForbidden());
        var issued = mvc.perform(post("/api/consultations/"+id+"/care-plan").header("Authorization","Bearer "+docToken)
            .contentType("application/json").content(plan(false))).andExpect(status().isOk())
            .andExpect(jsonPath("$.doctorFee").value(800)).andExpect(jsonPath("$.medicineTotal").value(51))
            .andExpect(jsonPath("$.total").value(851)).andExpect(jsonPath("$.status").value("ISSUED"))
            .andReturn().getResponse().getContentAsString();
        var medicine = json.readTree(json.readTree(issued).get("itemsJson").asText()).get(0);
        org.assertj.core.api.Assertions.assertThat(medicine.get("morningDose").asText()).isEqualTo("test morning");
        org.assertj.core.api.Assertions.assertThat(medicine.get("mealTiming").asText()).isEqualTo("AFTER_MEAL");
        mvc.perform(post("/api/appointments/"+id+"/demo-pay").header("Authorization","Bearer "+patientToken)).andExpect(status().isBadRequest());
        String other=register("outsider@journey.test");
        mvc.perform(post("/api/appointments/"+id+"/accept").header("Authorization","Bearer "+other)).andExpect(status().isForbidden());
        mvc.perform(post("/api/appointments/"+id+"/accept").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));
        for(int retry=0;retry<2;retry++) mvc.perform(post("/api/appointments/"+id+"/demo-pay").header("Authorization","Bearer "+patientToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DEMO_PAID")).andExpect(jsonPath("$.deliveryStatus").value("DEMO_QUEUED"));
        mvc.perform(get("/api/dashboard").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk())
            .andExpect(jsonPath("$.demoGrossRevenue").value(851)).andExpect(jsonPath("$.demoDoctorEarnings").value(800))
            .andExpect(jsonPath("$.patientsConsulted").value(1)).andExpect(jsonPath("$.patientsReportedRecovered").value(0));
        mvc.perform(get("/api/dashboard").header("Authorization","Bearer "+other)).andExpect(status().isOk()).andExpect(jsonPath("$.completedVisits").value(0));
        mvc.perform(post("/api/consultations/"+id+"/care-plan").header("Authorization","Bearer "+docToken)
            .contentType("application/json").content(plan(false))).andExpect(status().isBadRequest());
    }
    @Test void referralCreatesFeeOnlyInvoiceWithoutDelivery() throws Exception {
        long id=inProgress();
        mvc.perform(post("/api/consultations/"+id+"/care-plan").header("Authorization","Bearer "+docToken).contentType("application/json").content(plan(true)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.inPersonRequired").value(true)).andExpect(jsonPath("$.medicineTotal").value(0));
        mvc.perform(post("/api/appointments/"+id+"/accept").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk());
        mvc.perform(post("/api/appointments/"+id+"/demo-pay").header("Authorization","Bearer "+patientToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.deliveryStatus").value("NOT_REQUIRED"));
    }
    @Test void slotRemovalPreservesBookingsAndPreventsReuse() throws Exception {
        long slot=createSlot(15);
        mvc.perform(delete("/api/schedule/slots/"+slot).header("Authorization","Bearer "+patientToken)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/schedule/slots/"+slot).header("Authorization","Bearer "+docToken)).andExpect(status().isOk());
        mvc.perform(get("/api/schedule/slots/"+doctor.getId()).header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(post("/api/appointments/book").header("Authorization","Bearer "+patientToken).contentType("application/json")
            .content(json.writeValueAsString(Map.of("slotId",slot,"reasonForVisit","Removed slot")))).andExpect(status().isBadRequest());
        long booked=createSlot(16);book(booked,patientToken);
        mvc.perform(delete("/api/schedule/slots/"+booked).header("Authorization","Bearer "+docToken)).andExpect(status().isBadRequest());
    }
    @Test void onlyAdministratorCanCreateDoctor() throws Exception {
        String body=json.writeValueAsString(Map.of("fullName","New Doctor","email","new-doctor@journey.test","password",PASSWORD,
            "specialization","General medicine","consultationFee",900,"yearsOfExperience",3));
        mvc.perform(post("/api/doctors").header("Authorization","Bearer "+patientToken).contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/doctors").header("Authorization","Bearer "+adminToken).contentType("application/json").content(body)).andExpect(status().isOk())
            .andExpect(jsonPath("$.fullName").value("New Doctor")).andExpect(jsonPath("$.account.password").doesNotExist());
        mvc.perform(post("/api/doctors").header("Authorization","Bearer "+adminToken).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        String newToken=login("new-doctor@journey.test");
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+newToken)).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("DOCTOR"));
    }
    @Test void staleSessionDoesNotBreakPublicPages() throws Exception {
        mvc.perform(get("/api/doctors").header("Authorization","Bearer stale-token")).andExpect(status().isOk()).andExpect(jsonPath("$[0].account.password").doesNotExist());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer stale-token")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("PATIENT")).andExpect(jsonPath("$.fullName").value("Test Patient"))
            .andExpect(jsonPath("$.bloodGroup").value("O+")).andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+docToken)).andExpect(status().isOk())
            .andExpect(jsonPath("$.fullName").value("Test Doctor")).andExpect(jsonPath("$.specialization").value("General medicine"))
            .andExpect(jsonPath("$.bloodGroup").doesNotExist());
        mvc.perform(post("/api/auth/login").contentType("application/json").content("{\"email\":\"patient@journey.test\",\"password\":\"wrong\"}")).andExpect(status().isUnauthorized());
    }
    @Test void rolesAndOwnershipAreEnforced() throws Exception {
        long id=book(createSlot(10),patientToken);
        String other=register("other@journey.test");
        mvc.perform(put("/api/appointments/cancel/"+id).header("Authorization","Bearer "+other)).andExpect(status().isForbidden());
        mvc.perform(get("/api/patients").header("Authorization","Bearer "+patientToken)).andExpect(status().isForbidden());
        mvc.perform(get("/api/appointments").header("Authorization","Bearer "+docToken)).andExpect(status().isForbidden());
        mvc.perform(post("/api/consultations/"+id+"/approve").header("Authorization","Bearer "+patientToken)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/doctors/"+doctor.getId()).header("Authorization","Bearer "+patientToken)).andExpect(status().isForbidden());
    }
    @Test void cancellationReleasesSlotAndPreventsDoubleBooking() throws Exception {
        long slot=createSlot(11); long appointment=book(slot,patientToken);
        mvc.perform(post("/api/appointments/book").header("Authorization","Bearer "+patientToken).contentType("application/json")
            .content(json.writeValueAsString(Map.of("slotId",slot,"reasonForVisit","Duplicate")))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/appointments/cancel/"+appointment).header("Authorization","Bearer "+patientToken)).andExpect(status().isNoContent());
        assertThat(slots.findById(slot).orElseThrow().isBooked()).isFalse();
        book(slot,patientToken);
    }
    @Test void validatesTimesAndRegistration() throws Exception {
        createSlot(12);
        LocalDateTime start=LocalDateTime.now().plusDays(2).withHour(12).withMinute(0).withSecond(0).withNano(0);
        mvc.perform(post("/api/schedule/slots").header("Authorization","Bearer "+docToken).param("start",start.toString())
            .param("end",start.plusMinutes(20).toString())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/schedule/slots").header("Authorization","Bearer "+docToken)
            .param("start",LocalDateTime.now().minusDays(1).toString()).param("end",LocalDateTime.now().toString())).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/register").contentType("application/json").content("{}")).andExpect(status().isBadRequest());
    }
    @Test void adminDeactivationBlocksExistingTokensWithoutDeletingHistory() throws Exception {
        long appointment=book(createSlot(13),patientToken);
        long patientId=result(mvc.perform(get("/api/patients").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk())).get(0).get("id").asLong();
        mvc.perform(delete("/api/patients/"+patientId).header("Authorization","Bearer "+adminToken)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+patientToken)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/doctors/"+doctor.getId()).header("Authorization","Bearer "+adminToken)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+docToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/doctors")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/appointments").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(appointment));
    }
}
