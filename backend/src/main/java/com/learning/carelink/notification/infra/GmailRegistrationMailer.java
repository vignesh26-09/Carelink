package com.learning.carelink.notification.infra;

import jakarta.mail.MessagingException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GmailRegistrationMailer {
    private static final Logger log = LoggerFactory.getLogger(GmailRegistrationMailer.class);
    private final JavaMailSender sender;
    private final String from;
    private final boolean configured;

    public GmailRegistrationMailer(JavaMailSender sender, MailProperties mail) {
        this.sender = sender;
        this.from = mail.getUsername();
        boolean authenticationRequired = Boolean.parseBoolean(mail.getProperties().getOrDefault("mail.smtp.auth", "true"));
        this.configured = from != null && !from.isBlank()
                && (!authenticationRequired || (mail.getPassword() != null && !mail.getPassword().isBlank()));
    }

    public void requireConfigured() {
        if (!configured) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Registration email is currently unavailable.");
        }
    }

    public boolean isConfigured() { return configured; }

    public void sendVerificationCode(String recipient, String code) {
        requireConfigured();
        String instruction = "Enter this code on the CareLink email verification screen to finish your registration.";
        String expiration = "The code expires in 10 minutes.";
        String unexpectedRequest = "If you did not request a CareLink code, you can ignore this email.";
        send(recipient, "Your CareLink registration code",
                code + "\n\n" + instruction + " " + expiration + "\n\n" + unexpectedRequest,
                "<p><strong>" + code + "</strong></p><p>" + instruction + " " + expiration
                        + "</p><p>" + unexpectedRequest + "</p>");
    }

    public void sendNotice(String recipient, String subject, String text) {
        send(recipient, subject, text, null);
    }

    public void sendMultipartNotice(String recipient,String subject,String text,String html) { send(recipient,subject,text,html); }

    private void send(String recipient, String subject, String text, String html) {
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, html != null, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(recipient);
            helper.setSubject(subject);
            if (html == null) helper.setText(text);
            else helper.setText(text, html);
            sender.send(message);
        } catch (MessagingException | MailException ex) {
            log.warn("Gmail SMTP could not send a CareLink email.");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "We could not send the verification email. Please try again.");
        }
    }
}
