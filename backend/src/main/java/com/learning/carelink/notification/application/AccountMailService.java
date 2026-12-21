package com.learning.carelink.notification.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.auth.domain.AccountEmailCode;
import com.learning.carelink.notification.infra.GmailRegistrationMailer;

import com.learning.carelink.common.config.CarelinkProperties;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;
import java.time.Instant;
import java.time.Duration;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.net.http.*;
import java.util.Map;
import java.util.List;
import java.io.IOException;

@Service @Slf4j
public class AccountMailService {
    private final ObjectMapper json;
    private final GmailRegistrationMailer gmail;
    private final CarelinkProperties.Mail settings;

    public AccountMailService(ObjectMapper json, GmailRegistrationMailer gmail, CarelinkProperties properties) {
        this.json = json;
        this.gmail = gmail;
        this.settings = properties.mail();
    }
    protected HttpClient createClient() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }
    public boolean isConfigured() {
        return gmail.isConfigured() || (settings.enabled() && !settings.from().isBlank() && !settings.apiKey().isBlank());
    }

    public boolean isDevelopmentAccount(String email) {
        return isSampleAddress(email);
    }

    public static boolean isSampleAddress(String email) {
        return List.of("cardiologist@carelink.com", "dermatologist@carelink.com", "physician@carelink.com", "admin@carelink.com").contains(email)
                || email.endsWith(".test");
    }

    public boolean sendNotice(String email, String subject, String text) {
        return "ACCEPTED".equals(send(email, subject, text));
    }

    public String notifyAccount(String email, String role, boolean welcome) {
        if (!isConfigured()) return "NOT_CONFIGURED";
        if (isDevelopmentAccount(email)) return "DEVELOPMENT_ACCOUNT";
        String message = (welcome ? "Your CareLink account has been created successfully." : "Your CareLink account was signed in successfully.")
                + "\n\nAccount: " + email + "\nRole: " + role + "\nTime (UTC): " + Instant.now()
                + "\n\nOpen CareLink to view your appointments and care team."
                + "\nIf you did not perform this action, contact your clinic administrator."
                + "\n\nCareLink will never ask you to send your password by email.";
        return send(email,welcome ? "Welcome to CareLink" : "New sign-in to your CareLink account",message,html(message));
    }

    public void sendCode(String email, com.learning.carelink.auth.domain.AccountEmailCode.Purpose purpose, String code, String linkToken) {
        String action = purpose == com.learning.carelink.auth.domain.AccountEmailCode.Purpose.LOGIN
                ? "sign-in" : "password reset";
        String message = "Your CareLink " + action + " code is " + code
                + ".\n\nThis code expires in 10 minutes. If you didn't request it, ignore this email.";
        if (linkToken != null) {
            String link = settings.signInUrl().resolve("#carelink-sign-in=" + linkToken + "&email="
                    + URLEncoder.encode(email, StandardCharsets.UTF_8)).toASCIIString();
            message = "Sign in to CareLink using this link:\n" + link + "\n\n" + message;
        }
        if ("FAILED".equals(send(email, "Your CareLink " + action, message,html(message)))) {
            log.warn("The email provider did not accept a CareLink account code.");
        }
    }

    private static String html(String message) {
        return "<html><body><p>"+org.springframework.web.util.HtmlUtils.htmlEscape(message).replace("\n","<br>")+"</p></body></html>";
    }

    public boolean sendMultipartNotice(String email,String subject,String text,String html) {
        return "ACCEPTED".equals(send(email,subject,text,html));
    }

    private String send(String email,String subject,String message) { return send(email,subject,message,null); }

    private String send(String email, String subject, String message,String html) {
        if (gmail.isConfigured()) {
            try {
                if(html==null) gmail.sendNotice(email,subject,message);
                else gmail.sendMultipartNotice(email,subject,message,html);
                return "ACCEPTED";
            } catch (org.springframework.web.server.ResponseStatusException ex) {
                return "FAILED";
            }
        }
        try (HttpClient client = createClient()) {
            Map<String,Object> body=new java.util.HashMap<>(Map.of("from",settings.from(),"to",List.of(email),"subject",subject,"text",message));
            if(html!=null) body.put("html",html);
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + settings.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() >= 200 && response.statusCode() < 300 ? "ACCEPTED" : "FAILED";
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "FAILED";
        } catch (IOException | java.io.UncheckedIOException ex) {
            log.warn("Account notification could not reach the email provider.");
            return "FAILED";
        }
    }
}
