package com.learning.carelink;

import com.learning.carelink.account.domain.*;
import com.learning.carelink.appointment.api.BookingRequestDto;
import com.learning.carelink.appointment.application.AppointmentService;
import com.learning.carelink.appointment.domain.*;
import com.learning.carelink.doctor.domain.*;
import com.learning.carelink.patient.domain.*;
import com.learning.carelink.scheduling.domain.*;
import com.learning.carelink.common.error.AppointmentLimitExceededException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
class BookingConcurrencyTest {
    @Autowired AccountRepository accounts;
    @Autowired DoctorProfileRepository doctors;
    @Autowired PatientProfileRepository patients;
    @Autowired AvailabilitySlotRepository slots;
    @Autowired AppointmentRepository appointments;
    @Autowired AppointmentService booking;
    @Autowired com.learning.carelink.appointment.application.BookingMaintenance maintenance;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test void expiredRequestsReleaseSlot() {
        var doctor=doctor("expiry");
        var slot=slot(doctor,0);
        var visit=booking.bookAppointment(patient("expiry"),new BookingRequestDto(slot.getId(),"Synthetic expiring visit"));
        jdbc.update("update appointments set requested_at=now()-interval '13 hours' where id=?",visit.getId());
        maintenance.maintain();
        assertThat(appointments.findById(visit.getId()).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.EXPIRED);
        assertThat(slots.findById(slot.getId()).orElseThrow().isBooked()).isFalse();
    }

    @Test void fiftyPatientsCompeteForOneSlot() throws Exception {
        var doctor=doctor("slot-race");
        var slot=slot(doctor,0);
        List<String> emails=IntStream.range(0,50).mapToObj(i->patient("slot-race-"+i)).toList();
        long won=race(50,i->book(emails.get(i),slot.getId()));
        assertThat(won).isEqualTo(1);
        assertThat(appointments.findByDoctorIdAndStatus(doctor.getId(),AppointmentStatus.PENDING)).hasSize(1);
    }

    @Test void concurrentPendingRequestsRespectPatientLimit() throws Exception {
        var doctor=doctor("pending-race");
        String email=patient("pending-race");
        var options=IntStream.range(0,12).mapToObj(i->slot(doctor,i)).toList();
        long won=race(options.size(),i->book(email,options.get(i).getId()));
        assertThat(won).isEqualTo(3);
        var patient=patients.findByAccountId(accounts.findByEmail(email).orElseThrow().getId()).orElseThrow();
        assertThat(appointments.countByPatientIdAndStatus(patient.getId(),AppointmentStatus.PENDING)).isEqualTo(3);
    }

    private boolean book(String email,Long slot) {
        try { booking.bookAppointment(email,new BookingRequestDto(slot,"Synthetic concurrency visit")); return true; }
        catch (IllegalArgumentException | AppointmentLimitExceededException expected) { return false; }
        catch (org.springframework.dao.DataIntegrityViolationException expected) { return false; }
    }

    private long race(int attempts,IntPredicate action) throws Exception {
        try(var executor=Executors.newVirtualThreadPerTaskExecutor()) {
            var ready=new CountDownLatch(attempts);
            var start=new CountDownLatch(1);
            var results=new ArrayList<Future<Boolean>>();
            for(int i=0;i<attempts;i++) {
                int index=i;
                results.add(executor.submit(()->{ready.countDown();start.await();return action.test(index);}));
            }
            if (!ready.await(15,TimeUnit.SECONDS)) throw new IllegalStateException("Workers did not start");
            start.countDown();
            long successes=0;
            for(var result:results) if(result.get(60,TimeUnit.SECONDS)) successes++;
            return successes;
        }
    }

    private DoctorProfile doctor(String name) {
        var account=accounts.save(Account.builder().email(name+"-doctor@demo.carelink.test").password("test-hash")
            .role(Role.DOCTOR).verified(true).build());
        return doctors.save(DoctorProfile.builder().account(account).fullName("Synthetic Doctor")
            .specialization("General").consultationFee(new BigDecimal("500")).build());
    }
    private String patient(String name) {
        String email=name+"@demo.carelink.test";
        var account=accounts.save(Account.builder().email(email).password("test-hash").role(Role.PATIENT).verified(true).build());
        patients.save(PatientProfile.builder().account(account).fullName("Synthetic Patient").bloodGroup("O+")
            .emergencyContact("0000000000").build());
        return email;
    }
    private AvailabilitySlot slot(DoctorProfile doctor,int offset) {
        LocalDateTime start=LocalDateTime.now().plusDays(2).withHour(8).withMinute(0).withSecond(0).withNano(0).plusMinutes(offset*30L);
        return slots.save(AvailabilitySlot.builder().doctor(doctor).startTime(start).endTime(start.plusMinutes(30)).build());
    }
}
