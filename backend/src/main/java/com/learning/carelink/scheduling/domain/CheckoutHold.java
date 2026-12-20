package com.learning.carelink.scheduling.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name="checkout_holds")
@Getter
@NoArgsConstructor
public class CheckoutHold {
    @Id @Column(name="slot_id")
    private Long slotId;
    @Column(name="account_id",nullable=false)
    private Long accountId;
    @Column(name="expires_at",nullable=false)
    private Instant expiresAt;
}
