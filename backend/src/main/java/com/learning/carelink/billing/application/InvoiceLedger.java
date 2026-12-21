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
    private final com.learning.carelink.common.config.CarelinkProperties properties;
    private final PaymentGateway gateway;

    public record InvoiceLine(String description,String quantity,String unitPrice,String tax) {}
    @io.swagger.v3.oas.annotations.media.Schema(name="LedgerInvoiceSummary")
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
    public void issued(CareInvoice invoice,CarePlanDto plan,InvoiceTotals totals) {
        String hospitalKey=jdbc.queryForObject("SELECT coalesce(h.public_id::text,'UNASSIGNED') FROM appointments a LEFT JOIN hospitals h ON h.id=a.hospital_id WHERE a.id=?",String.class,invoice.getAppointment().getId());
        int year=jdbc.queryForObject("SELECT extract(year FROM now() AT TIME ZONE coalesce(h.timezone,'Asia/Kolkata'))::int FROM appointments a LEFT JOIN hospitals h ON h.id=a.hospital_id WHERE a.id=?",Integer.class,invoice.getAppointment().getId());
        long number=jdbc.queryForObject("INSERT INTO invoice_sequences(hospital_key,invoice_year,last_number) VALUES (?,?,1) ON CONFLICT(hospital_key,invoice_year) DO UPDATE SET last_number=invoice_sequences.last_number+1 RETURNING last_number",Long.class,hospitalKey,year);
        String invoiceNumber="CL-"+hospitalKey+"-"+year+"-"+String.format(java.util.Locale.ROOT,"%06d",number);
        Long id=jdbc.queryForObject("""
            INSERT INTO invoices(appointment_id,hospital_id,number,status,subtotal,tax,total,currency,issued_at,legacy_invoice_id)
            SELECT a.id,a.hospital_id,?,'ISSUED',?,?,?,?,now(),? FROM appointments a WHERE a.id=?
            RETURNING id
            """,Long.class,invoiceNumber,totals.subtotal(),totals.tax(),totals.total(),properties.payments().currency(),invoice.getId(),invoice.getAppointment().getId());
        jdbc.update("""
            INSERT INTO invoice_lines(invoice_id,hospital_id,description,quantity,unit_price,tax,legacy_position)
            SELECT id,hospital_id,'Consultation',1,?,?,0 FROM invoices WHERE id=?
            """,invoice.getDoctorFee(),totals.lineTaxes().getFirst(),id);
        for(int position=0;position<plan.medicines().size();position++) {
            var medicine=plan.medicines().get(position);
            jdbc.update("""
                INSERT INTO invoice_lines(invoice_id,hospital_id,description,quantity,unit_price,tax,legacy_position)
                SELECT id,hospital_id,?,?,?,?,? FROM invoices WHERE id=?
                """,medicine.name(),medicine.quantity(),medicine.unitPrice(),totals.lineTaxes().get(position+1),position+1,id);
        }
    }

    @Transactional
    public void accepted(CareInvoice invoice) {
        jdbc.update("UPDATE invoices SET status='ACCEPTED',accepted_at=now(),version=version+1 WHERE legacy_invoice_id=? AND status='ISSUED'",invoice.getId());
    }

    @Transactional
    public void paid(CareInvoice invoice) {
        String key="legacy-demo-"+invoice.getId();
        var result=gateway.capture(key,invoice.getTotal(),properties.payments().currency());
        jdbc.update("UPDATE invoices SET status='PAID',paid_at=now(),version=version+1 WHERE legacy_invoice_id=? AND status='ACCEPTED'",invoice.getId());
        jdbc.update("""
            INSERT INTO payments(invoice_id,hospital_id,status,amount,currency,gateway,gateway_ref,idempotency_key,created_at)
            SELECT id,hospital_id,'SUCCEEDED',total,currency,?,?,?,now() FROM invoices WHERE legacy_invoice_id=?
            ON CONFLICT(idempotency_key) DO NOTHING
            """,result.gateway(),result.reference(),key,invoice.getId());
    }
}
