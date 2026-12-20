package com.learning.carelink.doctor.domain;

import jakarta.persistence.*;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name="doctor_hospital_memberships")
@Getter
@NoArgsConstructor
public class MembershipAccess {
    @Id private Long id;
    private UUID publicId;
    private Long doctorId;
    private String hospitalId;
    private String status;
}
