package com.learning.carelink.storage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "doctor_certificates")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class DoctorCertificate {
    @Id
    private Long accountId;

    @Column(nullable = false)
    private String mediaType;

    @Column(nullable = false)
    private byte[] content;
}
