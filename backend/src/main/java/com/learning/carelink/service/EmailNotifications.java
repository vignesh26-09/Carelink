package com.learning.carelink.service;

import com.learning.carelink.entity.Account;
import com.learning.carelink.entity.Appointment;
import com.learning.carelink.entity.PendingEmail;
import com.learning.carelink.entity.PendingEmail.Event;
import com.learning.carelink.repository.PendingEmailRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import com.learning.carelink.config.CarelinkProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class EmailNotifications {
    private final PendingEmailRepository queue;
    private final AccountMailService mail;
    private final TransactionTemplate transactions;
    private final CarelinkProperties properties;

    public String enqueue(Account account, Event event) {
        if (AccountMailService.isSampleAddress(account.getEmail())) return "DEVELOPMENT_ACCOUNT";
        queue.save(new PendingEmail(account.getEmail(), event));
        return "QUEUED";
    }

    public void appointmentChanged(Appointment appointment, Event event) {
        enqueue(appointment.getPatient().getAccount(), event);
        enqueue(appointment.getDoctor().getAccount(), event);
    }

    @Scheduled(fixedDelayString = "${carelink.notifications.outbox-poll-seconds}", timeUnit = java.util.concurrent.TimeUnit.SECONDS)
    public void deliverPending() {
        if (!properties.notifications().deliveryEnabled() || !mail.isConfigured()) return;
        for (int sent = 0; sent < 10; sent++) {
            if (!Boolean.TRUE.equals(transactions.execute(status -> deliverOne()))) return;
        }
    }

    private boolean deliverOne() {
        var pending = queue.findFirstBySendAfterLessThanEqualOrderBySendAfterAscIdAsc(Instant.now());
        if (pending.isEmpty()) return false;
        PendingEmail email = pending.get();
        if (mail.sendNotice(email.getRecipient(), email.getEvent().subject(), email.getEvent().message())) {
            queue.delete(email);
        } else {
            email.retry();
        }
        return true;
    }
}
