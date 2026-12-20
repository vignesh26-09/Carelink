package com.learning.carelink.scheduling.domain;

import com.learning.carelink.doctor.domain.DoctorProfile;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "availability_slots")

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AvailabilitySlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @org.hibernate.annotations.Generated(event=org.hibernate.generator.EventType.INSERT)
    @Column(name="public_id", insertable=false, updatable=false)
    private java.util.UUID publicId;
    @org.hibernate.annotations.Generated(event=org.hibernate.generator.EventType.INSERT)
    @Column(name="membership_id",insertable=false,updatable=false)
    private Long membershipId;


    // Many slots can belong to one doctor
    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "doctor_id", nullable = false)
    private DoctorProfile doctor;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    // Default = false (slot is available)
    @Builder.Default
    private boolean booked = false;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean withdrawn = false;

}
