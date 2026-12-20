package com.learning.carelink.account.domain;

import com.learning.carelink.account.domain.Role;
import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.*;
import java.time.Instant;
    import lombok.*;

    @Entity
    @Table(name="accounts")

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public class Account {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;

        @Column(unique = true, nullable = false, columnDefinition = "citext")
        private String email;

        @Column(name = "password_hash" , nullable = false)
        @JsonIgnore
        private String password;
        
        @Enumerated(EnumType.STRING)
        @Column(nullable = false)
        private Role role;

        @Builder.Default
        private boolean active =true;

        @Column(name = "password_revision", nullable = false)
        @JsonIgnore
        private int passwordRevision;

        @Column(name = "is_verified", nullable = false, columnDefinition = "boolean default false")
        private boolean verified;

        @Builder.Default
        @Column(name = "doctor_approved", nullable = false, columnDefinition = "boolean default true")
        private boolean doctorApproved = true;

        @Column(name = "master_admin", nullable = false, columnDefinition = "boolean default false")
        private boolean masterAdmin;

        @Column(name = "hospital_id")
        private String hospitalId;

        @JsonIgnore
        @Column(length = 100)
        private String administratorName;

        @JsonIgnore
        @Column(length = 32)
        private String contactNumber;

        @JsonIgnore
        @Column(length = 160)
        private String qualification;

        public void updateProfileInformation(String name, String contactNumber, String qualification) {
            if (name != null) administratorName = name.strip();
            if (contactNumber != null) this.contactNumber = contactNumber.strip();
            if (qualification != null) this.qualification = qualification.strip();
        }

        public void assignHospital(String hospitalId) {
            this.hospitalId = hospitalId;
            invalidateSessions();
        }

        @JsonIgnore
        @Column(name = "google_subject", length = 255, unique = true)
        private String googleSubject;

        public void linkGoogle(String subject) {
            googleSubject = subject;
        }

        public boolean canPractice() {
            return active && verified && role == Role.DOCTOR && doctorApproved;
        }

        public void approveDoctor() {
            doctorApproved = true;
        }

        public void suspendDoctor() {
            if (doctorApproved) {
                doctorApproved = false;
                invalidateSessions();
            }
        }

        @JsonIgnore
        @Column(name = "otp_code", length = 64)
        private String otpCode;

        @JsonIgnore
        @Column(name = "otp_expires_at")
        private Instant otpExpiresAt;

        @JsonIgnore
        @Column(name = "otp_attempts", nullable = false, columnDefinition = "integer default 0")
        private int otpAttempts;

        @JsonIgnore
        @Column(name = "otp_request_count", nullable = false, columnDefinition = "integer default 0")
        private int otpRequestCount;

        @JsonIgnore
        @Column(name = "otp_window_started_at")
        private Instant otpWindowStartedAt;

        public boolean canRequestOtp(Instant now) {
            return otpWindowStartedAt == null || !now.isBefore(otpWindowStartedAt.plusSeconds(3600))
                    || otpRequestCount < 5;
        }

        public void issueOtp(String digest, Instant now) {
            if (otpWindowStartedAt == null || !now.isBefore(otpWindowStartedAt.plusSeconds(3600))) {
                otpWindowStartedAt = now;
                otpRequestCount = 0;
            }
            otpRequestCount++;
            otpCode = digest;
            otpExpiresAt = now.plusSeconds(600);
            otpAttempts = 0;
        }

        public boolean hasUsableOtp(Instant now) {
            return otpCode != null && otpExpiresAt != null && now.isBefore(otpExpiresAt) && otpAttempts < 5;
        }

        public void recordOtpFailure() {
            if (++otpAttempts == 5) {
                otpCode = null;
                otpExpiresAt = null;
            }
        }

        public void verifyEmail() {
            verified = true;
            otpCode = null;
            otpExpiresAt = null;
            otpAttempts = 0;
            otpRequestCount = 0;
            otpWindowStartedAt = null;
        }

        public void resetPassword(String encodedPassword) {
            password = encodedPassword;
            invalidateSessions();
        }

        public void invalidateSessions() {
            passwordRevision++;
        }

        public void setActive(boolean active) { this.active = active; }
        public void setPassword(String password) { this.password = password; }

        /* 
        public void setPassword(String password){
            this.password = password;
        } */
    }
