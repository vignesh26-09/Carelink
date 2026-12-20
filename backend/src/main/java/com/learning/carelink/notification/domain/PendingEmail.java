package com.learning.carelink.notification.domain;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.appointment.domain.Appointment;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "pending_emails", indexes = @Index(columnList = "send_after,id"))
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class PendingEmail {
    public enum Event {
        SIGN_IN("New sign-in", "A new sign-in to your CareLink account was recorded. If you did not sign in, change your password."),
        EMAIL_VERIFIED("Email verified", "Your CareLink email is verified."),
        APPOINTMENT_BOOKED("Appointment booked", "An appointment was booked."),
        APPOINTMENT_CONFIRMED("Appointment confirmed", "An appointment was confirmed."),
        APPOINTMENT_CANCELLED("Appointment cancelled", "An appointment was cancelled."),
        DOCTOR_CANCELLED_REBOOK("Appointment cancelled by doctor", "Your doctor cancelled the appointment. Please open CareLink to choose a new available time."),
        APPOINTMENT_RESCHEDULED("Appointment rescheduled", "An appointment was rescheduled."),
        APPOINTMENT_EXPIRED("Appointment expired", "An appointment request expired before confirmation."),
        APPOINTMENT_NO_SHOW("Appointment missed", "An appointment was marked as missed."),
        CONSULTATION_STARTED("Consultation started", "A consultation has started."),
        CONSULTATION_COMPLETED("Consultation completed", "A consultation is complete. Any care details are available in your account."),
        INVOICE_ACCEPTED("Invoice accepted", "An invoice was accepted."),
        DEMO_PAYMENT("Demo payment recorded", "A demo payment was recorded. No money was collected."),
        PASSWORD_RESET("Password changed", "Your CareLink password changed. If you did not request this, contact your clinic administrator."),
        DOCTOR_APPLIED("Doctor application submitted", "A doctor application is waiting for review."),
        DOCTOR_APPROVED("Doctor account approved", "Your CareLink doctor account is approved. You can now open your workspace."),
        DOCTOR_REJECTED("Doctor application reviewed", "Your hospital has reviewed your application. Sign in for the decision."),
        DOCTOR_SUSPENDED("Doctor membership suspended", "Your hospital has suspended your workspace access. Sign in for details."),
        ACCOUNT_CREATED("Account created", "Your CareLink account was created. Contact your clinic for access details."),
        ACCOUNT_DISABLED("Account deactivated", "Your CareLink account was deactivated."),
        ACCOUNT_ENABLED("Account reactivated", "Your CareLink account was reactivated."),
        AVAILABILITY_CHANGED("Availability updated", "Your appointment availability was updated.");

        private final String subject;
        private final String text;

        Event(String subject, String text) {
            this.subject = subject;
            this.text = text;
        }

        public String subject() { return "CareLink: " + subject; }
        public String message() { return text + "\n\nSign in to CareLink for details."; }
    }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 254)
    private String recipient;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Event event;
    @Column(name = "send_after", nullable = false)
    private Instant sendAfter;
    @Column(nullable = false)
    private int attempts;

    public PendingEmail(String recipient, Event event) {
        this.recipient = recipient;
        this.event = event;
        sendAfter = Instant.now();
    }

    public void retry() {
        attempts++;
        sendAfter = Instant.now().plusSeconds(60L * (1L << Math.min(attempts - 1, 6)));
    }
}
