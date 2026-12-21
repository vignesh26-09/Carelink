package com.learning.carelink.billing.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.appointment.application.VersionedAppointmentService;
import com.learning.carelink.common.security.DataCipher;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BillingPdfService {
    private final VersionedAppointmentService appointments;
    private final JdbcTemplate jdbc;
    private final DataCipher cipher;
    private record Header(String hospital,String doctor,String registration,String patient) {}

    public byte[] invoice(Account actor,UUID appointment,boolean receipt) {
        var details=appointments.invoice(actor,appointment);
        if(receipt && !details.invoice().status().equals("PAID")) throw new IllegalArgumentException("A receipt is available after payment.");
        Header header=header(appointment);
        return pdf(receipt?"Payment receipt":"Invoice",header,details.invoice().number(),document->{
            document.add(new Paragraph("Status: "+details.invoice().status()));
            PdfPTable table=new PdfPTable(new float[]{3,1,1,1});table.setWidthPercentage(100);
            for(String label:new String[]{"Description","Quantity","Unit price","Tax"}) table.addCell(label);
            for(var line:details.lines()) {table.addCell(line.description());table.addCell(line.quantity());table.addCell(line.unitPrice());table.addCell(line.tax());}
            document.add(table);
            document.add(new Paragraph("Subtotal: "+details.subtotal()+" "+details.invoice().currency()+" | Tax: "+details.tax()+" | Total: "+details.invoice().total()+" "+details.invoice().currency()));
        });
    }

    public byte[] prescription(Account actor,UUID appointment) {
        var details=appointments.consultation(actor,appointment);
        if(details.endedAt()==null) throw new IllegalArgumentException("Prescription is available after consultation completion.");
        return pdf("Prescription",header(appointment),details.id().toString(),document->{
            document.add(new Paragraph("Diagnosis: "+(details.diagnosis()==null?"":details.diagnosis())));
            PdfPTable table=new PdfPTable(new float[]{2,2,2,1,3});table.setWidthPercentage(100);
            for(String label:new String[]{"Medicine","Dose","Frequency","Days","Instructions"}) table.addCell(label);
            for(var line:details.prescription()) {table.addCell(line.medicine());table.addCell(text(line.dose()));table.addCell(text(line.frequency()));table.addCell(text(line.durationDays()));table.addCell(text(line.instructions()));}
            document.add(table);
            if(details.followUpDate()!=null) document.add(new Paragraph("Follow-up: "+details.followUpDate()));
        });
    }
    private Header header(UUID appointment) {
        return jdbc.queryForObject("""
            SELECT coalesce(h.name,'CareLink'),d.full_name,d.registration_number,coalesce(dep.full_name,p.full_name)
            FROM appointments a JOIN doctor_profiles d ON d.id=a.doctor_id JOIN patient_profiles p ON p.id=a.patient_id
            LEFT JOIN hospitals h ON h.id=a.hospital_id LEFT JOIN dependents dep ON dep.id=a.dependent_id WHERE a.public_id=?
            """,(rs,n)->new Header(rs.getString(1),rs.getString(2),cipher.decrypt(rs.getString(3),"doctor-registration"),rs.getString(4)),appointment);
    }
    private static String text(Object value) {return value==null?"":value.toString();}
    @FunctionalInterface private interface Content {void write(Document document) throws DocumentException;}
    private static byte[] pdf(String title,Header header,String reference,Content content) {
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        Document document=new Document(PageSize.A4,42,42,42,42);
        try {
            PdfWriter.getInstance(document,output);document.open();
            document.add(new Paragraph(header.hospital(),FontFactory.getFont(FontFactory.HELVETICA_BOLD,18)));
            document.add(new Paragraph(title,FontFactory.getFont(FontFactory.HELVETICA_BOLD,14)));
            document.add(new Paragraph("Patient: "+text(header.patient())));
            document.add(new Paragraph("Doctor: "+text(header.doctor())+" | Registration: "+text(header.registration())));
            document.add(new Paragraph("Reference: "+reference));
            document.add(new Paragraph(" "));
            content.write(document);
            document.close();return output.toByteArray();
        } catch(DocumentException e) {throw new IllegalStateException("PDF could not be generated.");}
        finally {if(document.isOpen()) document.close();}
    }
}
