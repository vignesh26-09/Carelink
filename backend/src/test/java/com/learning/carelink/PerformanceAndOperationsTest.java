package com.learning.carelink;

import com.learning.carelink.account.domain.*;
import com.learning.carelink.appointment.domain.*;
import com.learning.carelink.auth.api.AuthResponseDto;
import com.learning.carelink.auth.application.SessionService;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.security.JwtService;
import com.learning.carelink.doctor.domain.*;
import com.learning.carelink.patient.domain.*;
import com.learning.carelink.scheduling.domain.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import javax.sql.DataSource;
import net.ttddyy.dsproxy.QueryCountHolder;
import net.ttddyy.dsproxy.support.ProxyDataSourceBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="carelink.observability.metrics-token=synthetic-metrics-test-only-token-123456")
@org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability
@AutoConfigureMockMvc(print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE) @ActiveProfiles("test") @DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@Import(PerformanceAndOperationsTest.CountingConfig.class)
class PerformanceAndOperationsTest {
    @TestConfiguration(proxyBeanMethods=false)
    static class CountingConfig {
        @Bean static BeanPostProcessor queryCounter() {
            return new BeanPostProcessor() {
                @Override public Object postProcessAfterInitialization(Object bean,String name) {
                    if(bean instanceof DataSource source && name.equals("dataSource"))
                        return ProxyDataSourceBuilder.create(source).name("carelink-queries").countQuery().build();
                    return bean;
                }
            };
        }
    }
    @Autowired MockMvc mvc;
    @Autowired AccountRepository accounts;
    @Autowired PatientProfileRepository patients;
    @Autowired DoctorProfileRepository doctors;
    @Autowired AvailabilitySlotRepository slots;
    @Autowired AppointmentRepository appointments;
    @Autowired PasswordEncoder passwords;
    @Autowired SessionService sessions;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate jdbc;
    @Autowired CacheManager caches;

    @Test void queryBudgetsForFiveFrequentReadsAndCommittedInvalidation() throws Exception {
        String hash=passwords.encode("Synthetic-performance-password!");
        Account patient=accounts.save(Account.builder().email("perf-patient@example.test").password(hash).role(Role.PATIENT).verified(true).build());
        PatientProfile profile=patients.save(PatientProfile.builder().account(patient).fullName("Synthetic patient").bloodGroup("O+").emergencyContact("0000000000").build());
        for(int n=0;n<10;n++) {
            Account doctor=accounts.save(Account.builder().email("perf-doctor-"+n+"@example.test").password(hash).role(Role.DOCTOR).verified(true).build());
            DoctorProfile details=doctors.save(DoctorProfile.builder().account(doctor).fullName("Performance Doctor "+n).specialization("General").consultationFee(new BigDecimal("100.00")).build());
            var start=LocalDateTime.now().plusDays(1).withNano(0);
            AvailabilitySlot slot=slots.save(AvailabilitySlot.builder().doctor(details).startTime(start).endTime(start.plusMinutes(30)).booked(true).build());
            appointments.save(Appointment.builder().patient(profile).doctor(details).slot(slot).status(AppointmentStatus.COMPLETED).consultationFeeSnapshot(new BigDecimal("100.00")).reasonForVisit("Synthetic visit").build());
        }
        var proof=AuthResponseDto.builder().email(patient.getEmail()).token(jwt.generateToken(new AccountUserDetails(patient))).build();
        String token="Bearer "+sessions.begin(proof,new SessionService.Client("test",null)).response().getToken();
        for(String name:caches.getCacheNames()) caches.getCache(name).clear();
        // The counter measures actual JDBC statements on this request thread, including authentication and auditing.
        assertBudget("/api/doctors",null,3);
        assertBudget("/api/hospitals",null,3);
        assertBudget("/api/v1/doctors",null,3);
        assertBudget("/api/v1/appointments",token,12);
        assertBudget("/api/dashboard",token,8);
        boolean cached=false;
        for(int attempt=0;attempt<20;attempt++) {
            QueryCountHolder.clear();mvc.perform(get("/api/doctors")).andExpect(status().isOk());
            if(QueryCountHolder.getGrandTotal().getTotal()==0){cached=true;break;}
            Thread.sleep(100);
        }
        assertThat(cached).as("Warm public directory needs no database statements").isTrue();
        jdbc.update("UPDATE doctor_profiles SET full_name='Updated performance doctor' WHERE full_name='Performance Doctor 0'");
        boolean invalidated=false;
        for(int attempt=0;attempt<30;attempt++) {
            String body=mvc.perform(get("/api/doctors")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            if(body.contains("Updated performance doctor")){invalidated=true;break;}
            Thread.sleep(200);
        }
        assertThat(invalidated).as("Committed PostgreSQL directory update evicts cached response").isTrue();
    }
    private void assertBudget(String path,String token,int maximum) throws Exception {
        QueryCountHolder.clear();var request=get(path);if(token!=null)request.header("Authorization",token);
        mvc.perform(request).andExpect(status().isOk());
        long count=QueryCountHolder.getGrandTotal().getTotal();
        assertThat(count).as(path+" SQL statements").isBetween(1L,(long)maximum);
    }
    @Test void readinessMetricsAndCorrelationAreAvailableWithRestrictedAccess() throws Exception {
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").header("Authorization","Bearer invalid")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").header("Authorization","Bearer synthetic-metrics-test-only-token-123456"))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("carelink_bookings_total")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("carelink_outbox_lag_seconds")));
        var error=mvc.perform(get("/api/v1/doctors?size=0")).andExpect(status().isBadRequest()).andReturn().getResponse();
        assertThat(error.getContentAsString()).contains(error.getHeader("X-Request-Id"));
        String etag=mvc.perform(get("/api/hospitals")).andExpect(status().isOk()).andReturn().getResponse().getHeader("ETag");
        assertThat(etag).isNotBlank();
        mvc.perform(get("/api/hospitals").header("If-None-Match",etag)).andExpect(status().isNotModified());
    }
}
