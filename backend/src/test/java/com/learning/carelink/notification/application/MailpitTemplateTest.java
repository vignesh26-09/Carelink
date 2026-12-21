package com.learning.carelink.notification.application;

import com.learning.carelink.notification.domain.NotificationTemplate;
import com.learning.carelink.notification.infra.GmailRegistrationMailer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import java.net.URI;
import java.net.http.*;
import static org.assertj.core.api.Assertions.assertThat;

class MailpitTemplateTest {
    @Test void everyNoticeHasTextAndHtmlThroughSmtp() throws Exception {
        try(var mailbox=new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.27.8"))
                .withExposedPorts(1025,8025).waitingFor(Wait.forHttp("/api/v1/messages").forPort(8025).forStatusCode(200))) {
            mailbox.start();
            JavaMailSenderImpl sender=new JavaMailSenderImpl();sender.setHost(mailbox.getHost());sender.setPort(mailbox.getMappedPort(1025));
            MailProperties settings=new MailProperties();settings.setUsername("carelink@example.invalid");settings.getProperties().put("mail.smtp.auth","false");
            GmailRegistrationMailer mail=new GmailRegistrationMailer(sender,settings);
            ClassLoaderTemplateResolver resolver=new ClassLoaderTemplateResolver();resolver.setPrefix("templates/");resolver.setSuffix(".html");resolver.setTemplateMode("HTML");
            SpringTemplateEngine engine=new SpringTemplateEngine();engine.setTemplateResolver(resolver);
            String base="http://"+mailbox.getHost()+":"+mailbox.getMappedPort(8025);
            try(HttpClient http=HttpClient.newHttpClient()) {
                for(NotificationTemplate event:NotificationTemplate.values()) {
                    Context context=new Context();context.setVariable("subject",event.subject());context.setVariable("message",event.message());
                    String html=engine.process("mail/notice",context);
                    mail.sendMultipartNotice("patient@example.invalid",event.subject(),event.message(),html);
                    assertThat(read(http,base+"/view/latest.txt")).contains(event.message().split("\n")[0]);
                    assertThat(read(http,base+"/view/latest.html")).contains(event.subject());
                }
                mail.sendVerificationCode("patient@example.invalid","123456");
                assertThat(read(http,base+"/view/latest.txt")).contains("123456");
                assertThat(read(http,base+"/view/latest.html")).contains("123456");
            }
        }
    }
    private static String read(HttpClient http,String url) throws Exception {
        var result=http.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),HttpResponse.BodyHandlers.ofString());
        assertThat(result.statusCode()).isEqualTo(200);return result.body();
    }
}
