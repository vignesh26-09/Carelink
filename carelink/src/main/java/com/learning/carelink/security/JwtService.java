package com.learning.carelink.security; // Ensured package matches checklist

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;

import com.learning.carelink.entity.AccountEmailCode.Purpose;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

@Service
public class JwtService {

    // Exact field name injected via @Value as required by your checklist
    @Value("${carelink.jwt.secret}")
    private String secretKey;

    // A private field to safely hold the compiled cryptographic key in memory
    private SecretKey parsedSecretKey;

    private static final long JWT_EXPIRATION = 1000L * 60 * 60 * 24; // 24 hours

    // Initializes the key safely ONCE at startup using native Java 17 Hex handling
    @PostConstruct
    public void init() {
        byte[] keyBytes = java.util.HexFormat.of().parseHex(secretKey.trim());
        this.parsedSecretKey = Keys.hmacShaKeyFor(keyBytes);
    }

    // Exact method signature requirement 1: accepts UserDetails, returns String
    public String generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return Jwts.builder()
                .claims(extraClaims)
                .claim("passwordRevision", passwordRevision(userDetails))
                .subject(userDetails.getUsername()) 
                .issuedAt(new Date(System.currentTimeMillis())) 
                .expiration(new Date(System.currentTimeMillis() + JWT_EXPIRATION)) 
                .signWith(parsedSecretKey) // Uses the cached key optimized at startup
                .compact(); 
    }

    // Exact method signature requirement 3: parses JWT subject and returns email String
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    // Exact method signature requirement 2: accepts String and UserDetails, returns boolean
    public boolean isTokenValid(String token, UserDetails userDetails) {
        Claims claims = extractAllClaims(token);
        Integer revision = claims.get("passwordRevision", Integer.class);
        return (!(userDetails instanceof AccountUserDetails account) || account.getAccount().isVerified())
                && userDetails.getUsername().equals(claims.getSubject())
                && (revision == null ? 0 : revision) == passwordRevision(userDetails);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private int passwordRevision(UserDetails userDetails) {
        return userDetails instanceof AccountUserDetails account ? account.getAccount().getPasswordRevision() : 0;
    }

    public String emailCodeDigest(long accountId, Purpose purpose, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(parsedSecretKey.getEncoded(), "HmacSHA256"));
            String input = "carelink-email-code:" + accountId + ":" + purpose.name() + ":" + code;
            return HexFormat.of().formatHex(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not protect the email code.", ex);
        }
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(parsedSecretKey) // Verifies signatures smoothly using cached key
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}