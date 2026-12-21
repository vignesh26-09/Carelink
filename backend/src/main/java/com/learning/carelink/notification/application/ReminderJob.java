package com.learning.carelink.notification.application;

import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.notification.domain.NotificationTemplate;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class ReminderJob {
    private final JdbcTemplate jdbc;
    private final CarelinkProperties properties;
    private final EmailNotifications notifications;
    private final TransactionTemplate transactions;
    private record Visit(long id,long slot,long account,String email,String hospital) {}

    @Scheduled(initialDelay=60000,fixedDelay=60000)
    @SchedulerLock(name="appointmentReminders",lockAtMostFor="PT5M")
    public void remind() {
        for(int hours:properties.notifications().reminderHours()) {
            if(hours!=1 && hours!=24) continue;
            transactions.executeWithoutResult(tx->remindDue(hours));
        }
    }

    public void remindDue(int hours) {
        int minimum=hours==24?1:0;
        var visits=jdbc.query("""
            SELECT a.id,a.slot_id,p.account_id,ac.email::text,a.hospital_id
            FROM appointments a JOIN patient_profiles p ON p.id=a.patient_id JOIN accounts ac ON ac.id=p.account_id
            WHERE a.status='CONFIRMED' AND a.starts_at>now()+make_interval(hours=>?) AND a.starts_at<=now()+make_interval(hours=>?)
            AND NOT EXISTS (SELECT 1 FROM appointment_reminders r WHERE r.appointment_id=a.id AND r.slot_id=a.slot_id AND r.reminder_hours=?)
            ORDER BY a.starts_at LIMIT 100 FOR UPDATE OF a SKIP LOCKED
            """,(rs,n)->new Visit(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getString(4),rs.getString(5)),minimum,hours,hours);
        for(Visit visit:visits) {
            if(jdbc.update("INSERT INTO appointment_reminders(appointment_id,slot_id,reminder_hours) VALUES (?,?,?) ON CONFLICT DO NOTHING",visit.id(),visit.slot(),hours)==1)
                notifications.enqueue(visit.account(),visit.email(),visit.hospital(),hours==1?NotificationTemplate.APPOINTMENT_REMINDER_1H:NotificationTemplate.APPOINTMENT_REMINDER_24H);
        }
    }
}
