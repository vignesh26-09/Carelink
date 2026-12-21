package com.learning.carelink.common.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class OperationalMetrics {
    private final MeterRegistry registry;
    private final JdbcTemplate jdbc;
    private final Counter bookings,conflicts;
    private final AtomicLong outboxLag=new AtomicLong(),outboxPending=new AtomicLong(),outboxDead=new AtomicLong();

    public OperationalMetrics(MeterRegistry registry,JdbcTemplate jdbc) {
        this.registry=registry;this.jdbc=jdbc;
        bookings=registry.counter("carelink.bookings.created");conflicts=registry.counter("carelink.bookings.conflicts");
        Gauge.builder("carelink.outbox.lag.seconds",outboxLag,AtomicLong::get).description("Age of the oldest pending email").register(registry);
        Gauge.builder("carelink.outbox.pending",outboxPending,AtomicLong::get).register(registry);
        Gauge.builder("carelink.outbox.dead.letters",outboxDead,AtomicLong::get).register(registry);
        for(String method:java.util.List.of("password","email_code","google","mfa")) registry.counter("carelink.login.failures","method",method);
        for(String result:java.util.List.of("captured","refunded","rejected")) registry.counter("carelink.payment.outcomes","outcome",result);
    }
    public void bookingCreated() {afterCommit(bookings);}
    public void bookingConflict() {conflicts.increment();}
    public void loginFailure(String method) {registry.counter("carelink.login.failures","method",method).increment();}
    public void paymentCaptured() {afterCommit(registry.counter("carelink.payment.outcomes","outcome","captured"));}
    public void paymentRefunded() {afterCommit(registry.counter("carelink.payment.outcomes","outcome","refunded"));}
    public void paymentRejected() {registry.counter("carelink.payment.outcomes","outcome","rejected").increment();}
    private static void afterCommit(Counter counter) {
        if(TransactionSynchronizationManager.isSynchronizationActive() && TransactionSynchronizationManager.isActualTransactionActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){counter.increment();}});
        else counter.increment();
    }
    @Scheduled(initialDelay=10000,fixedDelay=15000)
    public void refreshOutbox() {
        jdbc.queryForObject("""
            SELECT coalesce(extract(epoch from now()-min(created_at) FILTER (WHERE status IN ('PENDING','FAILED'))),0)::bigint,
                   count(*) FILTER (WHERE status IN ('PENDING','FAILED')),count(*) FILTER (WHERE status='DEAD_LETTER')
            FROM outbox_events
            """,(rs,n)->{outboxLag.set(Math.max(0,rs.getLong(1)));outboxPending.set(rs.getLong(2));outboxDead.set(rs.getLong(3));return 0;});
    }
}
