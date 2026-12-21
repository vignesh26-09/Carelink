package com.learning.carelink.common.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.billing.domain.InvoiceStatus;
import com.learning.carelink.appointment.domain.AppointmentStatus;

/** Compatibility response contracts. Only explicitly selected fields are serialized. */
public final class ApiViews {
    private ApiViews() {}

    public record AccountSummary(Long id, String email, Role role, boolean active,
                                 boolean verified, boolean doctorApproved, boolean masterAdmin, String hospitalId) {}
    public record DoctorDirectoryEntry(Long id, String fullName, String specialization,
                                       BigDecimal consultationFee, Integer yearsOfExperience,
                                       String hospitalId, boolean demo) {}
    public record DoctorSummary(Long id, AccountSummary account, String fullName, String specialization,
                                BigDecimal consultationFee, Integer yearsOfExperience, boolean demo) {}
    public record PatientSummary(Long id, AccountSummary account, String fullName) {}
    public record ContactSummary(String email) {}
    public record VisitPatient(Long id, ContactSummary account, String fullName) {}
    public record SlotSummary(Long id, LocalDateTime startTime, LocalDateTime endTime,
                              boolean booked, boolean withdrawn) {}
    public record InvoiceSummary(Long id, BigDecimal doctorFee, BigDecimal medicineTotal, BigDecimal total,
                                  String itemsJson, InvoiceStatus status, boolean inPersonRequired, String referralNote,
                                  String outcome, LocalDateTime issuedAt, LocalDateTime acceptedAt,
                                  LocalDateTime paidAt, String deliveryStatus) {}
    public record AppointmentSummary(Long id, java.util.UUID publicId, VisitPatient patient, DoctorDirectoryEntry doctor, SlotSummary slot,
                                     AppointmentStatus status, String reasonForVisit, String diagnosis,
                                     String medications, BigDecimal consultationFeeSnapshot, InvoiceSummary invoice) {}
    public record HospitalSummary(String id, String name, String place, String focus) {}
}
