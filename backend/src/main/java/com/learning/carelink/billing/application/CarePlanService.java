package com.learning.carelink.billing.application;

import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.appointment.application.AppointmentAccessService;
import com.learning.carelink.appointment.domain.AppointmentStatus;
import com.learning.carelink.appointment.domain.AppointmentTransitions;
import com.learning.carelink.billing.domain.CareInvoice;
import com.learning.carelink.billing.domain.CareInvoiceRepository;
import com.learning.carelink.billing.domain.InvoiceStatus;
import com.learning.carelink.notification.application.EmailNotifications;

import com.learning.carelink.consultation.api.CarePlanDto;
import com.learning.carelink.notification.domain.NotificationTemplate;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.learning.carelink.common.config.CarelinkProperties;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service @RequiredArgsConstructor
public class CarePlanService {
    private final AppointmentAccessService appointments;
    private final CareInvoiceRepository invoices;
    private final ObjectMapper json;
    private final EmailNotifications notifications;
    private final InvoiceLedger ledger;
    private final com.learning.carelink.doctor.application.DoctorProfileService doctorProfiles;
    private final com.learning.carelink.consultation.application.ClinicalRecordService records;
    private final CarelinkProperties properties;
    private final com.learning.carelink.common.observability.OperationalMetrics metrics;

    private Appointment lock(Long id) {
        return appointments.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Appointment not found."));
    }
    @Transactional
    public CareInvoice complete(String email, Long id, CarePlanDto dto) {
        Appointment a = lock(id);
        if (!a.getDoctor().getAccount().getEmail().equals(email)) throw new AccessDeniedException("Not your appointment.");
        if(a.getHospitalId()!=null && !doctorProfiles.canPracticeAt(a.getDoctor().getId(),a.getHospitalId())) throw new AccessDeniedException("Doctor membership is not approved at this hospital.");
        if (a.getStatus() != AppointmentStatus.IN_PROGRESS || a.getInvoice() != null)
            throw new IllegalArgumentException("Only an in-progress consultation can be completed once.");
        if (dto.inPersonRequired() && (dto.referralNote() == null || dto.referralNote().isBlank()))
            throw new IllegalArgumentException("Explain why an in-person assessment is required.");
        if (dto.inPersonRequired() && !dto.medicines().isEmpty())
            throw new IllegalArgumentException("An in-person referral cannot include a medicine delivery order.");
        BigDecimal medicineTotal = dto.medicines().stream()
            .map(m -> m.unitPrice().multiply(BigDecimal.valueOf(m.quantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal fee = a.getConsultationFeeSnapshot() != null ? a.getConsultationFeeSnapshot() : a.getDoctor().getConsultationFee();
        InvoiceTotals totals=InvoiceTotals.calculate(fee,dto.medicines(),properties.payments().taxRate());
        String items;
        try { items = json.writeValueAsString(dto.medicines()); }
        catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid medicine details."); }
        CareInvoice invoice = invoices.save(CareInvoice.builder().appointment(a).doctorFee(fee)
            .medicineTotal(medicineTotal).total(totals.total()).itemsJson(items)
            .status(InvoiceStatus.ISSUED).inPersonRequired(dto.inPersonRequired()).referralNote(dto.referralNote())
            .outcome(dto.outcome().name()).issuedAt(LocalDateTime.now()).deliveryStatus("NOT_REQUESTED").build());
        ledger.issued(invoice,dto,totals);
        records.completeCarePlan(id,dto);
        a.setInvoice(invoice);
        a.setDiagnosis(dto.diagnosis().strip());
        a.setMedications(dto.medicines().stream().map(CarePlanDto.Medicine::name).collect(java.util.stream.Collectors.joining(", ")));
        AppointmentTransitions.transition(a,AppointmentStatus.COMPLETED);
        notifications.appointmentChanged(a, NotificationTemplate.CONSULTATION_COMPLETED);
        notifications.enqueue(a.getPatient().getAccount(),NotificationTemplate.INVOICE_ISSUED);
        return invoice;
    }
    private CareInvoice patientInvoice(String email, Appointment a) {
        if (!a.getPatient().getAccount().getEmail().equals(email)) throw new AccessDeniedException("Not your invoice.");
        if (a.getInvoice() == null) throw new ResourceNotFoundException("An invoice has not been issued for this visit.");
        return a.getInvoice();
    }
    @Transactional
    public CareInvoice accept(String email, Long id) {
        CareInvoice invoice = patientInvoice(email, lock(id));
        if (invoice.getStatus() == InvoiceStatus.ISSUED) {
            invoice.setAcceptedAt(LocalDateTime.now()); invoice.setStatus(InvoiceStatus.ACCEPTED);
            ledger.accepted(invoice);
            notifications.appointmentChanged(invoice.getAppointment(), NotificationTemplate.INVOICE_ACCEPTED);
        }
        return invoice;
    }
    @Transactional
    public CareInvoice demoPay(String email, Long id) {
        if (!properties.payments().demoEnabled()) throw new AccessDeniedException("Demo payment is disabled.");
        CareInvoice invoice = patientInvoice(email, lock(id));
        if (invoice.getStatus() == InvoiceStatus.DEMO_PAID) return invoice;
        if (invoice.getStatus() != InvoiceStatus.ACCEPTED) throw new IllegalArgumentException("Review and accept the invoice first.");
        invoice.setStatus(InvoiceStatus.DEMO_PAID);
        ledger.paid(invoice); invoice.setPaidAt(LocalDateTime.now());
        invoice.setDeliveryStatus(!invoice.isInPersonRequired() && !invoice.getItemsJson().equals("[]") ? "DEMO_QUEUED" : "NOT_REQUIRED");
        notifications.appointmentChanged(invoice.getAppointment(), NotificationTemplate.DEMO_PAYMENT);
        metrics.paymentCaptured();
        return invoice;
    }
}
