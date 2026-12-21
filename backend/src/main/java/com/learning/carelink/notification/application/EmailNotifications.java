package com.learning.carelink.notification.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.notification.domain.NotificationTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmailNotifications {
    private final JdbcTemplate jdbc;
    private final RealtimeEvents events;

    @Transactional
    public String enqueue(Account account,NotificationTemplate event) {
        return enqueue(account.getId(),account.getEmail(),account.getHospitalId(),event);
    }

    @Transactional
    public String enqueue(long accountId,String email,String hospital,NotificationTemplate event) {
        Long inbox=jdbc.queryForObject("""
            INSERT INTO notifications(recipient_id,hospital_id,channel,template,status)
            VALUES(?,(SELECT id FROM hospitals WHERE id=?),'IN_APP',?,'SENT') RETURNING id
            """,Long.class,accountId,hospital,event.name());
        events.user(accountId,"notification.created");
        if(event==NotificationTemplate.AVAILABILITY_CHANGED) {
            events.user(accountId,"slot.changed");
            if(hospital!=null) events.hospital(hospital,"slot.changed");
        }
        if(event==NotificationTemplate.INVOICE_ISSUED || event==NotificationTemplate.INVOICE_ACCEPTED || event==NotificationTemplate.DEMO_PAYMENT || event==NotificationTemplate.PAYMENT_REFUNDED)
            events.user(accountId,"invoice.updated");
        if(AccountMailService.isSampleAddress(email)) return "DEVELOPMENT_ACCOUNT";
        jdbc.update("""
            INSERT INTO outbox_events(recipient_id,hospital_id,channel,template,payload,notification_id)
            VALUES(?,(SELECT id FROM hospitals WHERE id=?),'EMAIL',?,'{}'::jsonb,?)
            """,accountId,hospital,event.name(),inbox);
        return "QUEUED";
    }

    @Transactional
    public void appointmentChanged(Appointment appointment,NotificationTemplate event) {
        Account patient=appointment.getPatient().getAccount();
        Account doctor=appointment.getDoctor().getAccount();
        enqueue(patient.getId(),patient.getEmail(),appointment.getHospitalId(),event);
        enqueue(doctor.getId(),doctor.getEmail(),appointment.getHospitalId(),event);
        events.user(patient.getId(),"appointment.updated");
        events.user(doctor.getId(),"appointment.updated");
        if(appointment.getHospitalId()!=null) events.hospital(appointment.getHospitalId(),"appointment.updated");
    }
}
