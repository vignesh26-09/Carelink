package com.learning.carelink.scheduling.application;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.common.error.ResourceNotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AvailabilityRuleService {
    private final JdbcTemplate jdbc;
    private final CarelinkProperties properties;

    public record Membership(UUID id,String hospital,String status,String fee) {}
    public record Rule(UUID id,int weekday,LocalTime start,LocalTime end,int slotMinutes,LocalDate validFrom,LocalDate validTo) {}
    public enum ExceptionType { LEAVE, EXTRA_HOURS }
    public record ExceptionSummary(UUID id,java.time.Instant startsAt,java.time.Instant endsAt,ExceptionType type,String note) {}
    private record Scope(long id,String hospital) {}

    public PageResponse<Membership> memberships(long accountId,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("""
            SELECT count(*) FROM doctor_hospital_memberships m JOIN doctor_profiles d ON d.id=m.doctor_id WHERE d.account_id=?
            """,Long.class,accountId);
        var items=jdbc.query("""
            SELECT m.public_id,h.name,m.status,m.fee FROM doctor_hospital_memberships m
            JOIN doctor_profiles d ON d.id=m.doctor_id JOIN hospitals h ON h.id=m.hospital_id
            WHERE d.account_id=? ORDER BY h.name,m.id LIMIT ? OFFSET ?
            """,(rs,i)->new Membership(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getBigDecimal(4).toPlainString()),
            accountId,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    public PageResponse<Rule> rules(long accountId,UUID membership,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        Scope scope=scope(accountId,membership,false);
        long total=jdbc.queryForObject("SELECT count(*) FROM availability_rules WHERE membership_id=?",Long.class,scope.id());
        var items=jdbc.query("""
            SELECT public_id,weekday,start_time,end_time,slot_minutes,valid_from,valid_to
            FROM availability_rules WHERE membership_id=? ORDER BY weekday,start_time,id LIMIT ? OFFSET ?
            """,(rs,i)->rule(rs),scope.id(),size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public Rule create(long accountId,UUID membership,int weekday,LocalTime start,LocalTime end,Integer minutes,LocalDate from,LocalDate to) {
        Scope scope=scope(accountId,membership,true);
        int slotMinutes=minutes==null?properties.booking().defaultSlotMinutes():minutes;
        if (weekday<1 || weekday>7 || !start.isBefore(end) || slotMinutes<5 || slotMinutes>240
                || java.time.Duration.between(start,end).toMinutes()<slotMinutes || to!=null && to.isBefore(from))
            throw new IllegalArgumentException("Choose valid weekly availability and slot duration.");
        boolean overlaps=Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM availability_rules WHERE membership_id=? AND weekday=? AND start_time<?
                AND end_time>? AND valid_from<=coalesce(?::date,'infinity'::date)
                AND coalesce(valid_to,'infinity'::date)>=?)
            """,Boolean.class,scope.id(),weekday,end,start,to,from));
        if(overlaps) throw new IllegalArgumentException("This rule overlaps existing availability.");
        return jdbc.queryForObject("""
            INSERT INTO availability_rules(membership_id,hospital_id,weekday,start_time,end_time,slot_minutes,valid_from,valid_to)
            VALUES(?,?,?,?,?,?,?,?) RETURNING public_id,weekday,start_time,end_time,slot_minutes,valid_from,valid_to
            """,(rs,i)->rule(rs),scope.id(),scope.hospital(),weekday,start,end,slotMinutes,from,to);
    }

    @Transactional
    public void remove(long accountId,UUID membership,UUID ruleId) {
        Scope scope=scope(accountId,membership,true);
        if(jdbc.update("DELETE FROM availability_rules WHERE membership_id=? AND public_id=?",scope.id(),ruleId)==0)
            throw new ResourceNotFoundException("Availability rule not found.");
    }

    public PageResponse<ExceptionSummary> exceptions(long accountId,UUID membership,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        Scope scope=scope(accountId,membership,false);
        long total=jdbc.queryForObject("SELECT count(*) FROM availability_exceptions WHERE membership_id=?",Long.class,scope.id());
        var items=jdbc.query("""
            SELECT public_id,starts_at,ends_at,type,note FROM availability_exceptions
            WHERE membership_id=? ORDER BY starts_at,id LIMIT ? OFFSET ?
            """,(rs,i)->exception(rs),scope.id(),size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public ExceptionSummary addException(long accountId,UUID membership,java.time.Instant starts,java.time.Instant ends,ExceptionType type,String note) {
        if (!starts.isBefore(ends) || !starts.isAfter(java.time.Instant.now()))
            throw new IllegalArgumentException("Choose a future exception range.");
        jdbc.queryForObject("SELECT id FROM accounts WHERE id=? FOR UPDATE",Long.class,accountId);
        Scope scope=scope(accountId,membership,true);
        var start=starts.atOffset(java.time.ZoneOffset.UTC);
        var end=ends.atOffset(java.time.ZoneOffset.UTC);
        if(type==ExceptionType.LEAVE) {
            jdbc.queryForList("""
                SELECT l.id FROM slots s JOIN availability_slots l ON l.id=s.legacy_slot_id
                WHERE s.membership_id=? AND s.starts_at<? AND s.ends_at>? ORDER BY l.id FOR UPDATE OF l
                """,Long.class,scope.id(),end,start);
            boolean hasBookings=Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM slots s JOIN availability_slots l ON l.id=s.legacy_slot_id
                    WHERE s.membership_id=? AND s.starts_at<? AND s.ends_at>? AND l.booked)
                """,Boolean.class,scope.id(),end,start));
            if(hasBookings) throw new IllegalArgumentException("Cancel or reschedule booked visits before adding leave.");
            jdbc.update("""
                UPDATE availability_slots l SET withdrawn=true FROM slots s
                WHERE s.legacy_slot_id=l.id AND s.membership_id=? AND s.starts_at<? AND s.ends_at>? AND NOT l.booked
                """,scope.id(),end,start);
        }
        return jdbc.queryForObject("""
            INSERT INTO availability_exceptions(membership_id,hospital_id,starts_at,ends_at,type,note)
            VALUES(?,?,?,?,?,?) RETURNING public_id,starts_at,ends_at,type,note
            """,(rs,i)->exception(rs),scope.id(),scope.hospital(),start,end,type.name(),note);
    }

    @Transactional
    public void removeException(long accountId,UUID membership,UUID id) {
        Scope scope=scope(accountId,membership,true);
        if(jdbc.update("DELETE FROM availability_exceptions WHERE membership_id=? AND public_id=?",scope.id(),id)==0)
            throw new ResourceNotFoundException("Availability exception not found.");
    }

    private static ExceptionSummary exception(ResultSet rs) throws SQLException {
        return new ExceptionSummary(rs.getObject(1,UUID.class),rs.getObject(2,java.time.OffsetDateTime.class).toInstant(),
            rs.getObject(3,java.time.OffsetDateTime.class).toInstant(),ExceptionType.valueOf(rs.getString(4)),rs.getString(5));
    }

    private Scope scope(long accountId,UUID membership,boolean lock) {
        var result=jdbc.query("""
            SELECT m.id,m.hospital_id FROM doctor_hospital_memberships m JOIN doctor_profiles d ON d.id=m.doctor_id
            WHERE m.public_id=? AND d.account_id=? AND m.status='APPROVED'
            """+(lock?" FOR UPDATE OF m":""),(rs,i)->new Scope(rs.getLong(1),rs.getString(2)),membership,accountId);
        return result.stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Approved hospital membership not found."));
    }

    private static Rule rule(ResultSet rs) throws SQLException {
        return new Rule(rs.getObject(1,UUID.class),rs.getInt(2),rs.getObject(3,LocalTime.class),rs.getObject(4,LocalTime.class),
            rs.getInt(5),rs.getObject(6,LocalDate.class),rs.getObject(7,LocalDate.class));
    }
}
