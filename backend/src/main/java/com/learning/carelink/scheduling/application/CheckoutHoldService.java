package com.learning.carelink.scheduling.application;

import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.common.error.ResourceNotFoundException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CheckoutHoldService {
    private final SlotAccessService slots;
    private final AccountAccessService accounts;
    private final JdbcTemplate jdbc;
    private final CarelinkProperties properties;
    public record Hold(UUID slotId,Instant expiresAt) {}
    private record Existing(long accountId,Instant expiry) {}

    @Transactional
    public Hold hold(long accountId,UUID slotId) {
        accounts.findByIdForUpdate(accountId).orElseThrow();
        var slot=slots.findByPublicId(slotId).orElseThrow(()->new ResourceNotFoundException("Slot not found."));
        slot=slots.findByIdForUpdate(slot.getId()).orElseThrow();
        if(slot.isBooked()||slot.isWithdrawn()||!slot.getStartTime().isAfter(LocalDateTime.now())
            ||slot.getStartTime().isAfter(LocalDateTime.now().plusDays(properties.booking().horizonDays())))
            throw new IllegalArgumentException("Slot is not available.");
        var existing=existing(slot.getId());
        if(existing!=null && existing.expiry().isAfter(Instant.now())) {
            if(existing.accountId()!=accountId) throw conflict();
            return new Hold(slotId,existing.expiry());
        }
        clear(slot.getId());
        if(!slot.getDoctor().getAccount().canPractice()||!slots.hasBookableMembership(slot.getId()))
            throw new IllegalArgumentException("This doctor is no longer available.");
        Instant expiry=Instant.now().plus(properties.booking().slotHoldMinutes(),ChronoUnit.MINUTES);
        var time=expiry.atOffset(java.time.ZoneOffset.UTC);
        jdbc.update("INSERT INTO checkout_holds(slot_id,account_id,expires_at) VALUES(?,?,?)",slot.getId(),accountId,time);
        jdbc.update("UPDATE slots SET status='HELD',held_until=? WHERE legacy_slot_id=? AND status='OPEN'",time,slot.getId());
        return new Hold(slotId,expiry);
    }

    @Transactional
    public void release(long accountId,UUID slotId) {
        var slot=slots.findByPublicId(slotId).orElseThrow(()->new ResourceNotFoundException("Slot not found."));
        slots.findByIdForUpdate(slot.getId()).orElseThrow();
        var existing=existing(slot.getId());
        if(existing!=null && existing.accountId()==accountId) clear(slot.getId());
    }

    /** Called after the booking transaction has acquired the legacy slot lock. */
    @Transactional
    public void consume(long accountId,long slotId) {
        var existing=existing(slotId);
        if(existing!=null && existing.expiry().isAfter(Instant.now()) && existing.accountId()!=accountId)
            throw conflict();
        clear(slotId);
    }

    private Existing existing(long id) {
        return jdbc.query("SELECT account_id,expires_at FROM checkout_holds WHERE slot_id=?",
            (rs,i)->new Existing(rs.getLong(1),rs.getObject(2,java.time.OffsetDateTime.class).toInstant()),id)
            .stream().findFirst().orElse(null);
    }

    private void clear(long id) {
        jdbc.update("DELETE FROM checkout_holds WHERE slot_id=?",id);
        jdbc.update("UPDATE slots SET status='OPEN',held_until=NULL WHERE legacy_slot_id=? AND status='HELD'",id);
    }

    private static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,"Another patient is holding this slot.");
    }
}
