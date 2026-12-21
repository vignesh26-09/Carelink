package com.learning.carelink.billing.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.common.config.CarelinkProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service @RequiredArgsConstructor
public class RazorpayWebhook {
    private final CarelinkProperties properties;
    private final ObjectMapper json;
    private final JdbcTemplate jdbc;

    @Transactional
    public void receive(byte[] body,String signature,String eventId) {
        String secret=properties.payments().webhookSecret();
        if(!"razorpay".equals(properties.payments().provider()) || secret==null || secret.isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Payment webhook is disabled.");
        if(body.length>262144 || eventId==null || !eventId.matches("[A-Za-z0-9_-]{1,255}") || !valid(body,signature,secret))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Webhook verification failed.");
        try {
            String type=json.readTree(body).path("event").asText();
            if(!type.matches("[a-zA-Z0-9_.]{1,100}")) throw new IllegalArgumentException("Invalid webhook event.");
            jdbc.update("INSERT INTO payment_webhooks(event_id,event_type) VALUES (?,?) ON CONFLICT DO NOTHING",eventId,type);
        } catch(java.io.IOException e) {throw new IllegalArgumentException("Invalid webhook event.");}
    }
    static boolean valid(byte[] body,String signature,String secret) {
        if(signature==null || !signature.matches("[0-9a-fA-F]{64}")) return false;
        try {
            Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            return MessageDigest.isEqual(mac.doFinal(body),HexFormat.of().parseHex(signature));
        } catch(java.security.GeneralSecurityException ex) {throw new IllegalStateException("Webhook verification unavailable.");}
    }
}
