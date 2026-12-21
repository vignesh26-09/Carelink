package com.learning.carelink.billing.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.security.ClinicalScope;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.NotificationTemplate;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RefundService {
    private final JdbcTemplate jdbc;
    private final PaymentGateway gateway;
    private final EmailNotifications notifications;
    private final com.learning.carelink.common.observability.OperationalMetrics metrics;
    public record Refund(UUID id,String amount,String currency) {}
    private record Payment(long id,long invoice,String hospital,String status,String gateway,String reference,BigDecimal amount,String currency,long patient,String email) {}

    @Transactional
    public Refund refund(Account admin,UUID invoiceId,String reason) {
        String hospital=ClinicalScope.hospital(admin);
        if(hospital==null) throw new AccessDeniedException("Hospital assignment required.");
        Payment payment=jdbc.query("""
            SELECT p.id,i.id,i.hospital_id,p.status,p.gateway,p.gateway_ref,p.amount,p.currency,pa.account_id,ac.email::text
            FROM invoices i JOIN payments p ON p.invoice_id=i.id JOIN appointments a ON a.id=i.appointment_id
            JOIN patient_profiles pa ON pa.id=a.patient_id JOIN accounts ac ON ac.id=pa.account_id
            WHERE i.public_id=? AND i.hospital_id=? AND p.status IN ('SUCCEEDED','REFUNDED') FOR UPDATE OF i,p
            """,(rs,n)->new Payment(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getBigDecimal(7),rs.getString(8),rs.getLong(9),rs.getString(10)),invoiceId,hospital)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Payment not found."));
        var previous=jdbc.query("SELECT public_id,amount,currency FROM refunds WHERE payment_id=?",(rs,n)->new Refund(rs.getObject(1,UUID.class),rs.getBigDecimal(2).toPlainString(),rs.getString(3)),payment.id());
        if(!previous.isEmpty()) return previous.getFirst();
        if(!payment.status().equals("SUCCEEDED") || !payment.gateway().equals("simulated")) throw new IllegalArgumentException("Payment cannot be refunded through this adapter.");
        String key="refund-"+payment.id();
        var result=gateway.refund(key,payment.reference(),payment.amount(),payment.currency());
        Refund refund=jdbc.queryForObject("""
            INSERT INTO refunds(payment_id,hospital_id,amount,currency,reason,gateway_ref,idempotency_key,actor_id)
            VALUES (?,?,?,?,?,?,?,?) RETURNING public_id,amount,currency
            """,(rs,n)->new Refund(rs.getObject(1,UUID.class),rs.getBigDecimal(2).toPlainString(),rs.getString(3)),payment.id(),hospital,payment.amount(),payment.currency(),reason.strip(),result.reference(),key,admin.getId());
        jdbc.update("UPDATE payments SET status='REFUNDED' WHERE id=?",payment.id());
        jdbc.update("UPDATE invoices SET status='REFUNDED',version=version+1 WHERE id=?",payment.invoice());
        jdbc.update("UPDATE care_invoices SET status='REFUNDED',version=version+1 WHERE id=(SELECT legacy_invoice_id FROM invoices WHERE id=?)",payment.invoice());
        notifications.enqueue(payment.patient(),payment.email(),hospital,NotificationTemplate.PAYMENT_REFUNDED);
        metrics.paymentRefunded();
        return refund;
    }
}
