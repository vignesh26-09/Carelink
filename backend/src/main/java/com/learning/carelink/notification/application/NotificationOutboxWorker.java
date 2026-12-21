package com.learning.carelink.notification.application;

import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.notification.domain.NotificationTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
@RequiredArgsConstructor
public class NotificationOutboxWorker {
    private final JdbcTemplate jdbc;
    private final AccountMailService mail;
    private final CarelinkProperties properties;
    private final TransactionTemplate transactions;
    private final TemplateEngine templates;

    private record Due(long id,String template,String email,int attempts) {}

    @Scheduled(fixedDelayString="${carelink.notifications.outbox-poll-seconds}",timeUnit=java.util.concurrent.TimeUnit.SECONDS)
    public void deliverPending() {
        if(!properties.notifications().deliveryEnabled() || !mail.isConfigured()) return;
        for(int i=0;i<10;i++) if(!Boolean.TRUE.equals(transactions.execute(tx->deliverOne()))) return;
    }

    public boolean deliverOne() {
        var due=jdbc.query("""
            SELECT o.id,o.template,coalesce(a.email::text,o.payload->>'recipient'),o.attempts
            FROM outbox_events o LEFT JOIN accounts a ON a.id=o.recipient_id
            WHERE o.channel='EMAIL' AND o.status IN ('PENDING','FAILED') AND o.next_attempt_at<=now()
            ORDER BY o.next_attempt_at,o.id LIMIT 1 FOR UPDATE OF o SKIP LOCKED
            """,(rs,n)->new Due(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getInt(4)));
        if(due.isEmpty()) return false;
        Due event=due.getFirst();
        boolean sent=false;
        try {
            NotificationTemplate value=NotificationTemplate.valueOf(event.template());
            if(event.email()!=null && !AccountMailService.isSampleAddress(event.email())) {
                Context context=new Context(java.util.Locale.ENGLISH);
                context.setVariable("subject",value.subject());
                context.setVariable("message",value.message());
                String html=templates.process("mail/notice",context);
                sent=mail.sendMultipartNotice(event.email(),value.subject(),value.message(),html);
            }
        } catch(RuntimeException ignored) { }
        int attempts=event.attempts()+1;
        String state=sent?"SENT":attempts>=properties.notifications().maxAttempts()?"DEAD_LETTER":"FAILED";
        long delay=60L*(1L<<Math.min(attempts-1,6));
        jdbc.update("""
            UPDATE outbox_events SET attempts=?,status=?,next_attempt_at=now()+make_interval(secs=>?),
              delivered_at=CASE WHEN ? THEN now() ELSE delivered_at END WHERE id=?
            """,attempts,state,delay,sent,event.id());
        return true;
    }
}
