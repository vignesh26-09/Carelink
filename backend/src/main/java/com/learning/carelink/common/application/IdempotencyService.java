package com.learning.carelink.common.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IdempotencyService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @Transactional
    public <T> T execute(long accountId,String operation,String key,String fingerprint,Class<T> type,Supplier<T> action) {
        if (key == null || key.isBlank()) return action.get();
        if (key.length()>128 || !key.matches("[A-Za-z0-9._:-]+"))
            throw new IllegalArgumentException("Invalid idempotency key.");
        String digest = hash(fingerprint);
        jdbc.update("DELETE FROM idempotency_requests WHERE account_id=? AND operation=? AND request_key=? AND expires_at<=now()",
                accountId,operation,key);
        int inserted=jdbc.update("""
            INSERT INTO idempotency_requests(account_id,operation,request_key,request_hash,expires_at)
            VALUES(?,?,?,?,now()+interval '24 hours') ON CONFLICT DO NOTHING
            """,accountId,operation,key,digest);
        if (inserted == 0) {
            var previous=jdbc.queryForMap("""
                SELECT request_hash,response FROM idempotency_requests
                WHERE account_id=? AND operation=? AND request_key=? FOR UPDATE
                """,accountId,operation,key);
            if (!digest.equals(previous.get("request_hash")))
                throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
                    "This idempotency key has already been used for another request.");
            try { return json.readValue(previous.get("response").toString(),type); }
            catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException("Stored response could not be read."); }
        }
        T result=action.get();
        try {
            jdbc.update("UPDATE idempotency_requests SET response=?::jsonb WHERE account_id=? AND operation=? AND request_key=?",
                    json.writeValueAsString(result),accountId,operation,key);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Could not store the idempotent response.");
        }
        return result;
    }

    private static String hash(String fingerprint) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(fingerprint.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 is unavailable."); }
    }
}
