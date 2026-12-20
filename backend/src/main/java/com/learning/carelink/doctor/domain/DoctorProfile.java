package com.learning.carelink.doctor.domain;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.scheduling.domain.AvailabilitySlot;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "doctor_profiles")

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DoctorProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @org.hibernate.annotations.Generated(event=org.hibernate.generator.EventType.INSERT)
    @Column(name="public_id", insertable=false, updatable=false)
    private java.util.UUID publicId;
     
    @OneToOne
    @JoinColumn(name ="account_id", unique = true, nullable = false )
    private Account account;
     
    @Column(nullable = false)
    private String specialization;

    private String fullName;

    @Column(name = "consultation_fee" , nullable = false)
    private BigDecimal consultationFee;

    private Integer yearsOfExperience;

    @JsonIgnore
    @Convert(converter=com.learning.carelink.common.security.RegistrationNumberConverter.class)
    @Column(length=1024)
    private String registrationNumber;

    @JsonIgnore
    private Long approvedByAccountId;

    @JsonIgnore
    private Instant approvedAt;

    public boolean isDemo() {
        return account.getEmail().endsWith("@demo.carelink.test");
    }

    @JsonIgnore
    @OneToMany(mappedBy = "doctor", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<AvailabilitySlot> availabilitySlots = new ArrayList<>();
}
