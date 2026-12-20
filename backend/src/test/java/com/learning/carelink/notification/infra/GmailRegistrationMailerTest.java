package com.learning.carelink.notification.infra;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.javamail.JavaMailSender;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class GmailRegistrationMailerTest {
    @Test void authenticatedSmtpRequiresCredentials() {
        var config = new MailProperties();
        config.setUsername("sender@example.test");
        config.getProperties().put("mail.smtp.auth", "true");
        var sender = mock(JavaMailSender.class);
        assertThat(new GmailRegistrationMailer(sender, config).isConfigured()).isFalse();
        config.setPassword("test-only");
        assertThat(new GmailRegistrationMailer(sender, config).isConfigured()).isTrue();
    }

    @Test void localCaptureCanUseUnauthenticatedSmtp() {
        var config = new MailProperties();
        config.setUsername("sender@example.test");
        config.getProperties().put("mail.smtp.auth", "false");
        assertThat(new GmailRegistrationMailer(mock(JavaMailSender.class), config).isConfigured()).isTrue();
    }
}
