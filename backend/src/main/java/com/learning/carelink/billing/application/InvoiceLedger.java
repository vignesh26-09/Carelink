package com.learning.carelink.billing.application;

import com.learning.carelink.billing.domain.CareInvoice;
import com.learning.carelink.consultation.api.CarePlanDto;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InvoiceLedger {
    private final JdbcTemplate jdbc;

    public record InvoiceLine(String description,String quantity,String unitPrice,String tax) {}
    public record InvoiceSummary(java.util.UUID id,java.util.UUID appointmentId,String number,String status,String currency,String total) {}
    public record InvoiceDetails(InvoiceSummary invoice,String subtotal,String tax,java.util.List<InvoiceLine> lines) {}

    public com.learning.carelink.common.api.PageResponse<InvoiceSummary> patientInvoices(long accountId,int page,int size) {
        var request=com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.unsorted());
        long total=jdbc.queryForObject("""
            SELECT count(*) FROM invoices i JOIN appointments a ON a.id=i.appointment_id
            JOIN patient_profiles p ON p.id=a.patient_id WHERE p.account_id=?
            """,Long.class,accountId);
        var items=jdbc.query("""
            SELECT i.public_id,a.public_id,i.number,i.status,i.currency,i.total FROM invoices i
            JOIN appointments a ON a.id=i.appointment_id JOIN patient_profiles p ON p.id=a.patient_id
            WHERE p.account_id=? ORDER BY i.id DESC LIMIT ? OFFSET ?
            """,(rs,i)->summary(rs),accountId,size,request.getOffset());
        return new com.learning.carelink.common.api.PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    public InvoiceDetails detail(long appointmentId) {
        return jdbc.query("""
            SELECT i.public_id,a.public_id,i.number,i.status,i.currency,i.total,i.subtotal,i.tax,i.id
            FROM invoices i JOIN appointments a ON a.id=i.appointment_id WHERE a.id=?
            """,(rs,i)->new InvoiceDetails(summary(rs),rs.getBigDecimal(7).toPlainString(),rs.getBigDecimal(8).toPlainString(),
                jdbc.query("SELECT description,quantity,unit_price,tax FROM invoice_lines WHERE invoice_id=? ORDER BY id LIMIT 100",
                (line,j)->new InvoiceLine(line.getString(1),line.getBigDecimal(2).toPlainString(),line.getBigDecimal(3).toPlainString(),line.getBigDecimal(4).toPlainString()),rs.getLong(9))),appointmentId)
            .stream().findFirst().orElseThrow(()->new com.learning.carelink.common.error.ResourceNotFoundException("Invoice not found."));
    }
    private static InvoiceSummary summary(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new InvoiceSummary(rs.getObject(1,java.util.UUID.class),rs.getObject(2,java.util.UUID.class),
            rs.getString(3),rs.getString(4),rs.getString(5),rs.getBigDecimal(6).toPlainString());
    }

    @Transactional
    public void issued(CareInvoice invoice,CarePlanDto plan) {
        Long id=jdbc.queryForObject("""
            INSERT INTO invoices(appointment_id,hospital_id,number,status,subtotal,tax,total,issued_at,legacy_invoice_id)
            SELECT a.id,a.hospital_id,?,'ISSUED',?,0,?,now(),? FROM appointments a WHERE a.id=?
            RETURNING id
            """,Long.class,"LEGACY-"+invoice.getId(),invoice.getTotal(),invoice.getTotal(),invoice.getId(),invoice.getAppointment().getId());
        jdbc.update("""
            INSERT INTO invoice_lines(invoice_id,hospital_id,description,quantity,unit_price,legacy_position)
            SELECT id,hospital_id,'Consultation',1,?,0 FROM invoices WHERE id=?
            """,invoice.getDoctorFee(),id);
        for(int position=0;position<plan.medicines().size();position++) {
            var medicine=plan.medicines().get(position);
            jdbc.update("""
                INSERT INTO invoice_lines(invoice_id,hospital_id,description,quantity,unit_price,legacy_position)
                SELECT id,hospital_id,?,?,?,? FROM invoices WHERE id=?
                """,medicine.name(),medicine.quantity(),medicine.unitPrice(),position+1,id);
        }
    }

    @Transactional
    public void accepted(CareInvoice invoice) {
        jdbc.update("UPDATE invoices SET status='ACCEPTED',accepted_at=now(),version=version+1 WHERE legacy_invoice_id=? AND status='ISSUED'",invoice.getId());
    }

    @Transactional
    public void paid(CareInvoice invoice) {
        jdbc.update("UPDATE invoices SET status='PAID',paid_at=now(),version=version+1 WHERE legacy_invoice_id=? AND status='ACCEPTED'",invoice.getId());
        jdbc.update("""
            INSERT INTO payments(invoice_id,hospital_id,status,amount,gateway,idempotency_key,created_at)
            SELECT id,hospital_id,'SUCCEEDED',total,'simulated',?,now() FROM invoices WHERE legacy_invoice_id=?
            ON CONFLICT(idempotency_key) DO NOTHING
            ""","legacy-demo-"+invoice.getId(),invoice.getId());
    }
}
