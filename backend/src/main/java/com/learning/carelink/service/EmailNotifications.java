package com.learning.carelink.service;

import com.learning.carelink.entity.Account;
import com.learning.carelink.entity.Appointment;
import com.learning.carelink.entity.PendingEmail;
import com.learning.carelink.entity.PendingEmail.Event;
import com.learning.carelink.repository.PendingEmailRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class EmailNotifications {
    private final PendingEmailRepository queue;
    private final AccountMailService mail;
    private final TransactionTemplate transactions;
    @Value("${carelink.notifications.delivery-enabled:true}")
    private boolean deliveryEnabled;

    public String enqueue(Account account, Event event) {
        if (AccountMailService.isSampleAddress(account.getEmail())) return "DEVELOPMENT_ACCOUNT";
        queue.save(new PendingEmail(account.getEmail(), event));
        return "QUEUED";
    }

    public void appointmentChanged(Appointment appointment, Event event) {
        enqueue(appointment.getPatient().getAccount(), event);
        enqueue(appointment.getDoctor().getAccount(), event);
    }

    @Scheduled(fixedDelay = 3000)
    public void deliverPending() {
        if (!deliveryEnabled || !mail.isConfigured()) return;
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
