package com.learning.carelink;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.doctor.domain.DoctorProfileRepository;
import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.patient.domain.PatientProfileRepository;
import com.learning.carelink.scheduling.domain.AvailabilitySlotRepository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.account.domain.Role;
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
    @Autowired com.learning.carelink.scheduling.application.SlotGenerationJob generator;
    static final String PASSWORD = "Test-only-password-2026!";
    private static String fixturePasswordHash;
    DoctorProfile doctor;
    String docToken, patientToken, adminToken;
    @BeforeEach void setup() throws Exception {
        if (fixturePasswordHash == null) fixturePasswordHash=encoder.encode(PASSWORD);
        Account doc=accounts.save(Account.builder().email("doctor@journey.test").password(fixturePasswordHash).role(Role.DOCTOR).verified(true).build());
        doctor=doctors.save(DoctorProfile.builder().account(doc).fullName("Test Doctor").specialization("General medicine").consultationFee(new BigDecimal("800")).yearsOfExperience(10).build());
        accounts.save(Account.builder().email("admin@journey.test").password(fixturePasswordHash).role(Role.CLINIC_ADMIN).verified(true).build());
        docToken=login("doctor@journey.test"); adminToken=login("admin@journey.test");
        patientToken=register("patient@journey.test");
    }
    String register(String email) throws Exception {
        Account account = accounts.save(Account.builder().email(email).password(fixturePasswordHash)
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
        var available=result(mvc.perform(get("/api/schedule/my").header("Authorization","Bearer "+docToken)).andExpect(status().isOk()));
        return available.get(available.size()-1).get("id").asLong();
    }
    long book(long slot, String token) throws Exception {
        return result(mvc.perform(post("/api/appointments/book").header("Authorization","Bearer "+token).contentType("application/json")
            .content(json.writeValueAsString(Map.of("slotId",slot,"reasonForVisit","Synthetic test visit")))).andExpect(status().isOk())).get("id").asLong();
    }
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping mappings;

    @Test void everyProtectedApiMappingRejectsAnonymousRequests() throws Exception {
        int checked=0;
        for(var entry:mappings.getHandlerMethods().entrySet()) {
            for(String pattern:entry.getKey().getPatternValues()) {
                if(!pattern.startsWith("/api/")) continue;
                String path=pattern.replaceAll("\\{[^}]+}","00000000-0000-0000-0000-000000000001");
                for(var method:entry.getKey().getMethodsCondition().getMethods()) {
                    if(com.learning.carelink.common.security.PublicEndpoints.matches(method.name(),pattern)) continue;
                    mvc.perform(request(org.springframework.http.HttpMethod.valueOf(method.name()),path))
                        .andExpect(status().isUnauthorized());
                    checked++;
                }
            }
        }
        assertThat(checked).isGreaterThan(100);
    }

    @Test void doctorMembershipsAreApprovedAndScheduledIndependently() throws Exception {
        var assigned=accounts.save(Account.builder().email("multi-doctor@journey.test").password(fixturePasswordHash)
            .role(Role.DOCTOR).verified(true).hospitalId("harbor").build());
        var profile=doctors.save(DoctorProfile.builder().account(assigned).fullName("Multi Hospital Doctor")
            .specialization("General").consultationFee(new BigDecimal("500")).build());
        String doctorAuth="Bearer "+login(assigned.getEmail());
        String professional=json.writeValueAsString(Map.of("name","Multi Hospital Doctor","specialty","General","registrationNumber","SYNTHETIC",
            "qualifications","Synthetic qualification","languages",java.util.List.of("English","Tamil"),"experience",5,"fee",500));
        mvc.perform(put("/api/v1/doctor/profile").header("Authorization",doctorAuth).contentType("application/json").content(professional))
            .andExpect(status().isOk()).andExpect(jsonPath("$.languages[1]").value("Tamil"));
        var certificate=new org.springframework.mock.web.MockMultipartFile("file","synthetic.pdf","application/pdf",
            "%PDF-1.4 synthetic".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT,"/api/profile/doctor/certificate")
            .file(certificate).header("Authorization",doctorAuth)).andExpect(status().isNoContent());
        accounts.save(Account.builder().email("harbor-review@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).hospitalId("harbor").build());
        accounts.save(Account.builder().email("lakeside-review@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).hospitalId("lakeside").build());
        String harbor="Bearer "+login("harbor-review@journey.test");
        String lakeside="Bearer "+login("lakeside-review@journey.test");
        String hospital=jdbc.queryForObject("select public_id::text from hospitals where id='lakeside'",String.class);
        String payload=json.writeValueAsString(Map.of("hospitalId",hospital,"fee",900,"modes",java.util.List.of("IN_PERSON")));
        String second=result(mvc.perform(post("/api/v1/doctor/memberships").header("Authorization",doctorAuth)
            .contentType("application/json").content(payload)).andExpect(status().isCreated())).get("id").asText();
        mvc.perform(post("/api/v1/admin/doctor-applications/"+second+"/approve").header("Authorization",lakeside))
            .andExpect(status().isNoContent());
        String first=jdbc.queryForObject("select public_id::text from doctor_hospital_memberships where doctor_id=? and hospital_id='harbor'",String.class,profile.getId());
        mvc.perform(post("/api/v1/admin/doctors/"+first+"/suspend").header("Authorization",harbor)
            .contentType("application/json").content(json.writeValueAsString(Map.of("reason","Synthetic suspension")))).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization",doctorAuth)).andExpect(status().isOk())
            .andExpect(jsonPath("$.doctorApproved").value(true));
        var day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(2);
        String rule=json.writeValueAsString(Map.of("weekday",day.getDayOfWeek().getValue(),"start","10:00","end","11:00",
            "slotMinutes",30,"validFrom",day.toString(),"validTo",day.toString()));
        mvc.perform(post("/api/v1/doctor/memberships/"+second+"/availability-rules").header("Authorization",doctorAuth)
            .contentType("application/json").content(rule)).andExpect(status().isCreated());
        generator.generateNow();
        long slot=jdbc.queryForObject("select id from availability_slots where doctor_id=? order by id limit 1",Long.class,profile.getId());
        long visit=book(slot,patientToken);
        assertThat(jdbc.queryForObject("select hospital_id from appointments where id=?",String.class,visit)).isEqualTo("lakeside");
        assertThat(jdbc.queryForObject("select consultation_fee_snapshot from appointments where id=?",BigDecimal.class,visit))
            .isEqualByComparingTo("900");
        String publicDoctor=jdbc.queryForObject("select public_id::text from doctor_profiles where id=?",String.class,profile.getId());
        mvc.perform(get("/api/v1/doctors/"+publicDoctor).param("membershipId",second)).andExpect(status().isOk())
            .andExpect(jsonPath("$.membershipId").value(second));
        mvc.perform(post("/api/v1/admin/doctor-applications/"+second+"/approve").header("Authorization",harbor))
            .andExpect(status().isNotFound());
    }

    @Test void platformHospitalAndAdminManagementAreScoped() throws Exception {
        accounts.save(Account.builder().email("platform@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).masterAdmin(true).build());
        String owner="Bearer "+login("platform@journey.test");
        String body=json.writeValueAsString(Map.of("name","Synthetic Hospital","address","Test City","focus","General care","timezone","Asia/Kolkata"));
        String hospital=result(mvc.perform(post("/api/v1/platform/hospitals").header("Authorization",owner)
            .contentType("application/json").content(body)).andExpect(status().isCreated())).get("id").asText();
        mvc.perform(get("/api/v1/platform/hospitals").header("Authorization","Bearer "+patientToken)).andExpect(status().isForbidden());
        String admin=json.writeValueAsString(Map.of("email","new-hospital-admin@journey.test","password",PASSWORD,"hospitalId",hospital));
        mvc.perform(post("/api/v1/platform/administrators").header("Authorization",owner).contentType("application/json").content(admin))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.hospitalId").value(hospital));
        String reviewer="Bearer "+login("new-hospital-admin@journey.test");
        mvc.perform(get("/api/v1/admin/hospital").header("Authorization",reviewer)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(hospital));
        String department=result(mvc.perform(post("/api/v1/admin/departments").header("Authorization",reviewer)
            .contentType("application/json").content(json.writeValueAsString(Map.of("name","Synthetic department"))))
            .andExpect(status().isCreated())).get("id").asText();
        mvc.perform(get("/api/v1/admin/departments").header("Authorization",reviewer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(delete("/api/v1/admin/departments/"+department).header("Authorization",owner)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/reports").header("Authorization",reviewer).param("from","2026-01-01").param("to","2026-02-01"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/reports/export").header("Authorization",reviewer).param("from","2026-01-01").param("to","2026-02-01"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/v1/platform/audit").header("Authorization",reviewer)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/audit").header("Authorization",reviewer)).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/platform/hospitals/"+hospital).header("Authorization",owner)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/hospitals/"+hospital)).andExpect(status().isNotFound());
    }

    @Test void checkoutHoldPreventsOtherPatientBooking() throws Exception {
        long slot=createSlot(14);
        String id=jdbc.queryForObject("select public_id::text from availability_slots where id=?",String.class,slot);
        String path="/api/v1/slots/"+id+"/hold";
        String other=register("hold-other@journey.test");
        mvc.perform(post(path).header("Authorization","Bearer "+patientToken)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.slotId").value(id));
        mvc.perform(post(path).header("Authorization","Bearer "+other)).andExpect(status().isConflict());
        mvc.perform(post("/api/appointments/book").header("Authorization","Bearer "+other)
            .contentType("application/json").content(json.writeValueAsString(Map.of("slotId",slot,"reasonForVisit","Synthetic visit"))))
            .andExpect(status().isConflict());
        book(slot,patientToken);
        assertThat(jdbc.queryForObject("select count(*) from checkout_holds where slot_id=?",Long.class,slot)).isZero();
    }

    @Test void patientRecordsAndRequestsArePrivate() throws Exception {
        String own="Bearer "+patientToken;
        String other="Bearer "+register("record-other@journey.test");
        String payload=json.writeValueAsString(Map.of("date","2020-01-01","category","OTHER","description","Synthetic entry"));
        String entry=result(mvc.perform(post("/api/v1/patient/medical-history").header("Authorization",own)
            .contentType("application/json").content(payload)).andExpect(status().isCreated())).get("id").asText();
        mvc.perform(delete("/api/v1/patient/medical-history/"+entry).header("Authorization",other)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/patient/medical-history").header("Authorization",own)).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/patient/medical-records").header("Authorization",own)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        String request=result(mvc.perform(post("/api/v1/patient/data-export-requests").header("Authorization",own))
            .andExpect(status().isAccepted())).get("id").asText();
        mvc.perform(post("/api/v1/patient/data-export-requests").header("Authorization",own))
            .andExpect(status().isAccepted()).andExpect(jsonPath("$.id").value(request));
        mvc.perform(get("/api/v1/patient/data-requests").header("Authorization",other)).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(0));
        byte[] file="%PDF-1.4 synthetic test".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var upload=new org.springframework.mock.web.MockMultipartFile("file","synthetic.pdf","application/pdf",file);
        String document=result(mvc.perform(multipart("/api/v1/patient/documents").file(upload).param("kind","LAB_REPORT")
            .header("Authorization",own)).andExpect(status().isCreated())).get("id").asText();
        var download=mvc.perform(get("/api/v1/patient/documents/"+document).header("Authorization",own)).andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(download)).andExpect(status().isOk()).andExpect(content().bytes(file));
        mvc.perform(get("/api/v1/patient/documents/"+document).header("Authorization",other)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/patient/documents/"+document).header("Authorization",own)).andExpect(status().isNoContent());
    }

    @Test void hospitalCanRejectOnlyItsOwnPendingApplication() throws Exception {
        var pending=accounts.save(Account.builder().email("pending-review@journey.test").password(fixturePasswordHash)
            .role(Role.DOCTOR).verified(true).doctorApproved(false).hospitalId("harbor").build());
        var profile=doctors.save(DoctorProfile.builder().account(pending).fullName("Pending Doctor")
            .specialization("General").consultationFee(new BigDecimal("500")).build());
        accounts.save(Account.builder().email("reviewer@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).hospitalId("harbor").build());
        accounts.save(Account.builder().email("outside-reviewer@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).hospitalId("lakeside").build());
        String reviewer="Bearer "+login("reviewer@journey.test");
        String outsider="Bearer "+login("outside-reviewer@journey.test");
        String membership=jdbc.queryForObject("select public_id::text from doctor_hospital_memberships where doctor_id=?",String.class,profile.getId());
        String path="/api/v1/admin/doctor-applications/"+membership+"/reject";
        String reason=json.writeValueAsString(Map.of("reason","Synthetic application review reason"));
        mvc.perform(post(path).header("Authorization",outsider).contentType("application/json").content(reason)).andExpect(status().isNotFound());
        mvc.perform(post(path).header("Authorization",reviewer).contentType("application/json").content(reason)).andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/doctor-applications").header("Authorization",reviewer))
            .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+login(pending.getEmail())))
            .andExpect(status().isOk()).andExpect(jsonPath("$.doctorApplicationStatus").value("REJECTED"))
            .andExpect(jsonPath("$.rejectionReason").value("Synthetic application review reason"));
        mvc.perform(post("/api/admin/doctor-applications/"+profile.getId()+"/approve").header("Authorization",reviewer))
            .andExpect(status().isBadRequest());
    }

    @Test void weeklyAvailabilityAndHospitalScopeAreEnforced() throws Exception {
        var assigned=accounts.save(Account.builder().email("assigned@journey.test").password(fixturePasswordHash)
            .role(Role.DOCTOR).verified(true).hospitalId("harbor").build());
        var profile=doctors.save(DoctorProfile.builder().account(assigned).fullName("Assigned Doctor")
            .specialization("General").consultationFee(new BigDecimal("500")).build());
        String token="Bearer "+login(assigned.getEmail());
        String membership=jdbc.queryForObject("select public_id::text from doctor_hospital_memberships where doctor_id=?",String.class,profile.getId());
        var day=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(2);
        String rule=json.writeValueAsString(Map.of("weekday",day.getDayOfWeek().getValue(),"start","10:00","end","11:00",
            "slotMinutes",30,"validFrom",day.toString(),"validTo",day.toString()));
        mvc.perform(post("/api/v1/doctor/memberships/"+membership+"/availability-rules")
            .header("Authorization",token).contentType("application/json").content(rule)).andExpect(status().isCreated());
        generator.generateNow();
        assertThat(jdbc.queryForObject("select count(*) from availability_slots where doctor_id=?",Long.class,profile.getId())).isEqualTo(2);
        long slotId=jdbc.queryForObject("select id from availability_slots where doctor_id=? order by id limit 1",Long.class,profile.getId());
        long visit=book(slotId,patientToken);
        assertThat(jdbc.queryForObject("select hospital_id from appointments where id=?",String.class,visit)).isEqualTo("harbor");
        accounts.save(Account.builder().email("harbor-admin@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).hospitalId("harbor").build());
        accounts.save(Account.builder().email("lakeside-admin@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).hospitalId("lakeside").build());
        String inScope="Bearer "+login("harbor-admin@journey.test");
        String outScope="Bearer "+login("lakeside-admin@journey.test");
        mvc.perform(get("/api/appointments").header("Authorization",inScope)).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(visit)).andExpect(jsonPath("$[0].reasonForVisit").doesNotExist());
        mvc.perform(get("/api/appointments").header("Authorization",outScope)).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        String id=jdbc.queryForObject("select public_id::text from appointments where id=?",String.class,visit);
        mvc.perform(get("/api/v1/appointments/"+id).header("Authorization",outScope)).andExpect(status().isForbidden());
    }

    @Test void hospitalStaffCanBookAndCheckInButCannotReadClinicalRecords() throws Exception {
        var assigned=accounts.save(Account.builder().email("frontdesk-doctor@journey.test").password(fixturePasswordHash)
            .role(Role.DOCTOR).verified(true).hospitalId("harbor").build());
        var profile=doctors.save(DoctorProfile.builder().account(assigned).fullName("Front Desk Doctor")
            .specialization("General").consultationFee(new BigDecimal("500")).build());
        String doctorAuth="Bearer "+login(assigned.getEmail());
        accounts.save(Account.builder().email("frontdesk-admin@journey.test").password(fixturePasswordHash)
            .role(Role.CLINIC_ADMIN).verified(true).hospitalId("harbor").build());
        String admin="Bearer "+login("frontdesk-admin@journey.test");
        String staffRequest=json.writeValueAsString(Map.of("email","staff@journey.test","password",PASSWORD,"name","Synthetic Staff"));
        mvc.perform(post("/api/v1/admin/staff").header("Authorization",admin).contentType("application/json").content(staffRequest))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.email").value("staff@journey.test"));
        String staff="Bearer "+login("staff@journey.test");
        LocalDateTime start=LocalDateTime.now().plusDays(2).withHour(10).withMinute(0).withSecond(0).withNano(0);
        mvc.perform(post("/api/schedule/slots").header("Authorization",doctorAuth)
            .param("start",start.toString()).param("end",start.plusMinutes(30).toString())).andExpect(status().isOk());
        String slotId=jdbc.queryForObject("select public_id::text from availability_slots where doctor_id=?",String.class,profile.getId());
        String patientId=jdbc.queryForObject("select p.public_id::text from patient_profiles p join accounts a on a.id=p.account_id where a.email='patient@journey.test'",String.class);
        String walkIn=json.writeValueAsString(Map.of("patientId",patientId,"slotId",slotId,"reason","Synthetic walk-in"));
        String visit=result(mvc.perform(post("/api/v1/staff/walk-in").header("Authorization",staff)
            .header("Idempotency-Key","staff-walk-in").contentType("application/json").content(walkIn))
            .andExpect(status().isCreated())).get("id").asText();
        mvc.perform(post("/api/v1/appointments/"+visit+"/confirm").header("Authorization",doctorAuth)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/appointments/"+visit+"/check-in").header("Authorization",staff))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CHECKED_IN"));
        mvc.perform(get("/api/v1/appointments/"+visit).header("Authorization",staff))
            .andExpect(status().isOk()).andExpect(jsonPath("$.reason").doesNotExist());
        mvc.perform(get("/api/v1/appointments/"+visit+"/consultation").header("Authorization",staff)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/appointments/"+visit+"/invoice").header("Authorization",staff)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/appointments/"+visit+"/start").header("Authorization",doctorAuth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mvc.perform(post("/api/v1/appointments/"+visit+"/complete").header("Authorization",doctorAuth).contentType("application/json").content(plan(false))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/appointments/"+visit+"/accept").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/appointments/"+visit+"/demo-pay").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk());
        String invoice=result(mvc.perform(get("/api/v1/appointments/"+visit+"/invoice").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk())).get("invoice").get("id").asText();
        String refundPath="/api/v1/admin/invoices/"+invoice+"/refund";
        String refundRequest="{\"reason\":\"Synthetic refund\"}";
        mvc.perform(post(refundPath).header("Authorization",staff).contentType("application/json").content(refundRequest)).andExpect(status().isForbidden());
        for(int retry=0;retry<2;retry++) mvc.perform(post(refundPath).header("Authorization",admin).contentType("application/json").content(refundRequest)).andExpect(status().isOk()).andExpect(jsonPath("$.amount").value("551.00"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refunds",Long.class)).isEqualTo(1L);
        mvc.perform(get("/api/v1/appointments/"+visit+"/invoice").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk()).andExpect(jsonPath("$.invoice.status").value("REFUNDED"));
    }

    @Test void familyMemberBookingRequiresOwnership() throws Exception {
        String request=json.writeValueAsString(Map.of("fullName","Synthetic Dependent","relation","child","dateOfBirth","2015-01-01"));
        String dependent=result(mvc.perform(post("/api/v1/patient/dependents").header("Authorization","Bearer "+patientToken)
            .contentType("application/json").content(request)).andExpect(status().isCreated())).get("id").asText();
        String other=register("other-family@journey.test");
        mvc.perform(get("/api/v1/patient/dependents").header("Authorization","Bearer "+other))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        long slot=createSlot(14);
        String slotId=jdbc.queryForObject("select public_id::text from availability_slots where id=?",String.class,slot);
        String payload=json.writeValueAsString(Map.of("slotId",slotId,"reason","Synthetic family visit","dependentId",dependent));
        mvc.perform(post("/api/v1/appointments").header("Authorization","Bearer "+patientToken).contentType("application/json").content(payload))
            .andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("select count(*) from appointments where dependent_id=(select id from dependents where public_id=?::uuid)",Long.class,dependent)).isEqualTo(1);
        mvc.perform(post("/api/v1/appointments").header("Authorization","Bearer "+other).contentType("application/json").content(payload))
            .andExpect(status().isNotFound());
    }

    @Test void publicDirectoryNeverReturnsAccountData() throws Exception {
        mvc.perform(get("/api/doctors")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].fullName").value("Test Doctor"))
            .andExpect(jsonPath("$[0].account").doesNotExist());
        mvc.perform(get("/api/v1/doctors").param("size","1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].name").value("Test Doctor"))
            .andExpect(jsonPath("$.content[0].id").isString())
            .andExpect(jsonPath("$.content[0].account").doesNotExist())
            .andExpect(jsonPath("$.content[0].email").doesNotExist())
            .andExpect(jsonPath("$.content[0].role").doesNotExist())
            .andExpect(jsonPath("$.content[0].verified").doesNotExist())
            .andExpect(jsonPath("$.content[0].masterAdmin").doesNotExist());
        mvc.perform(get("/api/v1/doctors").param("size","101")).andExpect(status().isBadRequest());
        String tag=mvc.perform(get("/api/v1/doctors")).andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag");
        assertThat(tag).isNotBlank();
        mvc.perform(get("/api/v1/doctors").header("If-None-Match",tag)).andExpect(status().isNotModified());
    }

    @Test void uuidBookingIsIdempotentAndRequiresPatientOwnership() throws Exception {
        long slot=createSlot(13);
        String doctorId=jdbc.queryForObject("select public_id::text from doctor_profiles where id=?",String.class,doctor.getId());
        String slotId=jdbc.queryForObject("select public_id::text from availability_slots where id=?",String.class,slot);
        mvc.perform(get("/api/v1/doctors/"+doctorId+"/slots")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/doctors/"+doctorId+"/slots").header("Authorization","Bearer "+patientToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(slotId));
        var document=new org.springframework.mock.web.MockMultipartFile("file","synthetic.pdf","application/pdf","%PDF-1.4 synthetic".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var attachment=result(mvc.perform(multipart("/api/v1/patient/documents").file(document).param("kind","ATTACHMENT")
            .header("Authorization","Bearer "+patientToken)).andExpect(status().isCreated())).get("id").asText();
        mvc.perform(post("/api/v1/patient/consents").header("Authorization","Bearer "+patientToken).contentType("application/json")
            .content("{\"type\":\"TERMS\",\"version\":\"test-v1\"}")).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/patient/consents").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].version").value("test-v1"));
        String request=json.writeValueAsString(Map.of("slotId",slotId,"reason","Synthetic booking","documentIds",java.util.List.of(attachment)));
        var first=result(mvc.perform(post("/api/v1/appointments").header("Authorization","Bearer "+patientToken)
            .header("Idempotency-Key","synthetic-request").contentType("application/json").content(request))
            .andExpect(status().isCreated()));
        String id=first.get("id").asText();
        mvc.perform(post("/api/v1/appointments").header("Authorization","Bearer "+patientToken)
            .header("Idempotency-Key","synthetic-request").contentType("application/json").content(request))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id));
        assertThat(jdbc.queryForObject("select count(*) from appointments where slot_id=?",Long.class,slot)).isEqualTo(1);
        mvc.perform(get("/api/v1/appointments/"+id).header("Authorization","Bearer "+patientToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REQUESTED"));
        String other=register("other-v1@journey.test");
        mvc.perform(get("/api/v1/appointments/"+id).header("Authorization","Bearer "+other)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/appointments/"+id+"/attachments").header("Authorization","Bearer "+docToken)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(attachment));
        mvc.perform(get("/api/v1/appointments/"+id+"/attachments").header("Authorization","Bearer "+other)).andExpect(status().isForbidden());
        long anotherSlot=createSlot(14);
        String replacementSlot=jdbc.queryForObject("select public_id::text from availability_slots where id=?",String.class,anotherSlot);
        mvc.perform(get("/api/v1/appointments/"+id+"/reschedule-slots").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(replacementSlot));
        String change=json.writeValueAsString(Map.of("slotId",replacementSlot,"reason","Synthetic change"));
        var rescheduled=result(mvc.perform(post("/api/v1/appointments/"+id+"/reschedule")
            .header("Authorization","Bearer "+patientToken).header("Idempotency-Key","synthetic-reschedule")
            .contentType("application/json").content(change)).andExpect(status().isOk()));
        assertThat(rescheduled.get("id").asText()).isNotEqualTo(id);
        mvc.perform(get("/api/v1/appointments/"+rescheduled.get("id").asText()+"/attachments").header("Authorization","Bearer "+patientToken)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(attachment));
        mvc.perform(get("/api/v1/appointments/"+id).header("Authorization","Bearer "+patientToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESCHEDULED"));
        assertThat(jdbc.queryForObject("select booked from availability_slots where id=?",Boolean.class,slot)).isFalse();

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

    @Test void notificationInboxIsPrivateAndReadStatePersists() throws Exception {
        String owner="Bearer "+patientToken;
        var inbox=result(mvc.perform(get("/api/v1/notifications?unread=true").header("Authorization",owner)).andExpect(status().isOk()));
        String id=inbox.get("content").get(0).get("id").asText();
        mvc.perform(patch("/api/v1/notifications/"+id+"/read").header("Authorization","Bearer "+docToken)).andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/notifications/"+id+"/read").header("Authorization",owner)).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/notifications/read-all").header("Authorization",owner)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notifications/unread-count").header("Authorization",owner)).andExpect(status().isOk()).andExpect(jsonPath("$.unread").value(0));
    }

    @Test void appointmentQueuesAMessageForBothAccountHolders() throws Exception {
        Account recipient = accounts.save(Account.builder().email("doctor@example.invalid")
                .password(fixturePasswordHash).role(Role.DOCTOR).verified(true).build());
        doctor = doctors.save(DoctorProfile.builder().account(recipient).fullName("Notification Doctor")
                .specialization("General medicine").consultationFee(new BigDecimal("800")).yearsOfExperience(10).build());
        docToken = login(recipient.getEmail());
        book(createSlot(9), register("patient@example.invalid"));
        assertThat(jdbc.queryForList("select a.email::text from outbox_events o join accounts a on a.id=o.recipient_id where o.template='APPOINTMENT_BOOKED'", String.class))
                .containsExactlyInAnyOrder("doctor@example.invalid", "patient@example.invalid");
    }

    @Test void onlyTheOwnerCanManageAdministratorsAndDeactivationRevokesAccess() throws Exception {
        String ownerEmail = "owner@journey.test";
        accounts.save(Account.builder().email(ownerEmail).password(fixturePasswordHash)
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
        String seenPatient=jdbc.queryForObject("select p.public_id::text from patient_profiles p join appointments a on a.patient_id=p.id where a.id=?",String.class,id);
        mvc.perform(get("/api/v1/doctor/patients/"+seenPatient+"/history").header("Authorization","Bearer "+docToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/doctor/patients/"+seenPatient+"/history").header("Authorization","Bearer "+other))
            .andExpect(status().isForbidden());
        String visitUuid=jdbc.queryForObject("select public_id::text from appointments where id=?",String.class,id);
        mvc.perform(get("/api/v1/appointments/"+visitUuid+"/consultation").header("Authorization","Bearer "+patientToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.prescription[0].medicine").isNotEmpty());
        mvc.perform(get("/api/v1/appointments/"+visitUuid+"/invoice").header("Authorization","Bearer "+patientToken))
            .andExpect(status().isOk()).andExpect(jsonPath("$.invoice.status").value("PAID"))
            .andExpect(jsonPath("$.invoice.number").value(org.hamcrest.Matchers.startsWith("CL-")))
            .andExpect(jsonPath("$.invoice.total").value("851.00"));
        for(String name:java.util.List.of("invoice.pdf","receipt.pdf","prescription.pdf")) {
            byte[] pdf=mvc.perform(get("/api/v1/appointments/"+visitUuid+"/"+name).header("Authorization","Bearer "+patientToken))
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf")).andReturn().getResponse().getContentAsByteArray();
            assertThat(new String(pdf,0,4,java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF");
            mvc.perform(get("/api/v1/appointments/"+visitUuid+"/"+name).header("Authorization","Bearer "+other)).andExpect(status().isForbidden());
        }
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
