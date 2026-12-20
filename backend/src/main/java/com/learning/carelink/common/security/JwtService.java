package com.learning.carelink.common.security;

import com.learning.carelink.auth.domain.AccountEmailCode; // Ensured package matches checklist

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import com.learning.carelink.common.config.CarelinkProperties;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;


import com.learning.carelink.auth.domain.AccountEmailCode.Purpose;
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

    private final SecretKey parsedSecretKey;
    private final long expirationMillis;
    private final String issuer;
    private final String audience;

    public JwtService(CarelinkProperties properties) {
        var jwt = properties.security().jwt();
        this.parsedSecretKey = Keys.hmacShaKeyFor(CarelinkProperties.decodeKey(jwt.secret()));
        this.expirationMillis = jwt.accessTtl().toMillis();
        this.issuer = jwt.issuer();
        this.audience = jwt.audience();
    }

    // Exact method signature requirement 1: accepts UserDetails, returns String
    public String generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return Jwts.builder()
                .claims(extraClaims)
                .header().keyId("carelink-v1").and()
                .issuer(issuer).audience().add(audience).and()
                .id(java.util.UUID.randomUUID().toString())
                .claim("passwordRevision", passwordRevision(userDetails))
                .subject(userDetails.getUsername())
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + expirationMillis))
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
                && revision != null && revision == passwordRevision(userDetails);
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
        var signed = Jwts.parser()
                .verifyWith(parsedSecretKey)
                .requireIssuer(issuer).requireAudience(audience)
                .build()
                .parseSignedClaims(token);
        if (!"carelink-v1".equals(signed.getHeader().getKeyId())) throw new io.jsonwebtoken.JwtException("Unknown signing key");
        return signed.getPayload();
    }
}
