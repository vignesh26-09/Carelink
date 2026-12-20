package com.learning.carelink.appointment.domain;

import com.learning.carelink.billing.domain.CareInvoice;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.scheduling.domain.AvailabilitySlot;
import com.learning.carelink.appointment.domain.AppointmentStatus;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "appointments")

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Appointment {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @org.hibernate.annotations.Generated(event=org.hibernate.generator.EventType.INSERT)
    @Column(name="public_id", insertable=false, updatable=false)
    private java.util.UUID publicId;

    @Version
    private long version;

    @org.hibernate.annotations.Generated(event=org.hibernate.generator.EventType.INSERT)
    @Column(name="hospital_id", insertable=false, updatable=false)
    private String hospitalId;

    @Column(name="dependent_id")
    private Long dependentId;
    @Enumerated(EnumType.STRING) @Builder.Default
    private VisitMode mode=VisitMode.IN_PERSON;
    public enum VisitMode { IN_PERSON, VIDEO }

    @Column(name="cancelled_by")
    private Long cancelledBy;
    private String cancelReason;
    private java.time.Instant cancelledAt;
    @Enumerated(EnumType.STRING) private CancellationPolicy cancellationPolicy;
    public enum CancellationPolicy { PATIENT_FREE, PATIENT_LATE, DOCTOR_CANCELLED, RESCHEDULED }

    @Column(name="requested_at", insertable=false, updatable=false)
    private java.time.Instant requestedAt;

    // Many appointments can belong to one patient
    @ManyToOne
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientProfile patient;

    // Many appointments can belong to one doctor
    @ManyToOne
    @JoinColumn(name = "doctor_id", nullable = false)
    private DoctorProfile doctor;

    // One slot can be referenced by an appointment
    @ManyToOne
    @JoinColumn(name = "slot_id", nullable = false)
    private AvailabilitySlot slot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AppointmentStatus status;

    private String reasonForVisit;

    // Stores large diagnosis text
    @Column(columnDefinition = "TEXT")
    private String diagnosis;

    // Stores large medication details
    @Column(columnDefinition = "TEXT")
    private String medications;

    @Column(precision = 12, scale = 2)
    private java.math.BigDecimal consultationFeeSnapshot;

    @OneToOne(mappedBy = "appointment")
    private CareInvoice invoice;
}
