package com.learning.carelink.appointment.application;

import com.learning.carelink.appointment.domain.*;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.NotificationTemplate;
import com.learning.carelink.scheduling.application.SlotAccessService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingMaintenance {
    private final AppointmentRepository appointments;
    private final SlotAccessService slots;
    private final EmailNotifications notifications;
    private final CarelinkProperties properties;
    private final TransactionTemplate transactions;
    private final JdbcTemplate jdbc;

    @Scheduled(initialDelay=60000,fixedDelay=60000)
    @SchedulerLock(name="bookingMaintenance",lockAtMostFor="PT10M")
    public void maintain() {
        Instant deadline=Instant.now().minus(properties.booking().confirmSlaHours(),ChronoUnit.HOURS);
        LocalDateTime grace=LocalDateTime.now().minusMinutes(properties.booking().noShowGraceMinutes());
        for(Long id:appointments.expiredConfirmationCandidates(deadline,PageRequest.of(0,100))) {
            transactions.executeWithoutResult(status->appointments.findByIdForUpdate(id).ifPresent(appointment->{
                if ((appointment.getStatus()==AppointmentStatus.PENDING || appointment.getStatus()==AppointmentStatus.REQUESTED)
                        && appointment.getRequestedAt()!=null && appointment.getRequestedAt().isBefore(deadline)) {
                    AppointmentTransitions.transition(appointment,AppointmentStatus.EXPIRED);
                    slots.findByIdForUpdate(appointment.getSlot().getId()).ifPresent(slot->slot.setBooked(false));
                    notifications.appointmentChanged(appointment,NotificationTemplate.APPOINTMENT_EXPIRED);
                }
            }));
        }
        for(Long id:appointments.noShowCandidates(grace,PageRequest.of(0,100))) {
            transactions.executeWithoutResult(status->appointments.findByIdForUpdate(id).ifPresent(appointment->{
                if (appointment.getStatus()==AppointmentStatus.CONFIRMED && appointment.getSlot().getStartTime().isBefore(grace)) {
                    AppointmentTransitions.transition(appointment,AppointmentStatus.NO_SHOW);
                    notifications.appointmentChanged(appointment,NotificationTemplate.APPOINTMENT_NO_SHOW);
                }
            }));
        }
        jdbc.update("DELETE FROM checkout_holds WHERE expires_at<=now()");
        jdbc.update("UPDATE slots SET status='OPEN',held_until=NULL WHERE status='HELD' AND held_until<=now()");
        jdbc.update("DELETE FROM idempotency_requests WHERE expires_at<=now()");
    }
}
