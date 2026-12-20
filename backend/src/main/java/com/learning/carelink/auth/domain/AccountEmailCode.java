package com.learning.carelink.auth.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "account_email_codes", uniqueConstraints = @UniqueConstraint(columnNames = {"account_id", "purpose"}))
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class AccountEmailCode {
    public enum Purpose { LOGIN, RESET, REGISTRATION }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "account_id", nullable = false)
    private Long accountId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Purpose purpose;
    @Column(length = 64)
    private String digest;
    @Column(name = "link_digest", length = 64)
    private String linkDigest;
    private Instant issuedAt;
    private Instant windowStartedAt;
    private int requests;
    private int attempts;

    public AccountEmailCode(Long accountId, Purpose purpose) {
        this.accountId = accountId;
        this.purpose = purpose;
    }

    public boolean canIssue(Instant now) {
        return (issuedAt == null || !now.isBefore(issuedAt.plusSeconds(60)))
                && (requests < 5 || !now.isBefore(windowStartedAt.plusSeconds(3600)));
    }

    public void issue(String digest, String linkDigest, Instant now) {
        if (windowStartedAt == null || !now.isBefore(windowStartedAt.plusSeconds(3600))) {
            windowStartedAt = now;
            requests = 0;
        }
        this.digest = digest;
        this.linkDigest = linkDigest;
        issuedAt = now;
        requests++;
        attempts = 0;
    }

    public boolean canVerify(Instant now) {
        return digest != null && attempts < 5 && now.isBefore(issuedAt.plusSeconds(600));
    }

    public void recordFailure() {
        if (++attempts == 5) invalidate();
    }

    public void invalidate() {
        digest = null;
        linkDigest = null;
    }
}
