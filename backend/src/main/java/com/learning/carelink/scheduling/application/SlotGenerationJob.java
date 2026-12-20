package com.learning.carelink.scheduling.application;

import com.learning.carelink.common.config.CarelinkProperties;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class SlotGenerationJob {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final CarelinkProperties properties;

    @Scheduled(initialDelay=60000,fixedDelay=3600000)
    @SchedulerLock(name="generateAvailabilitySlots",lockAtMostFor="PT30M")
    public void generate() {
        generateNow();
    }

    public void generateNow() {
        var memberships=jdbc.queryForList("""
            SELECT m.id FROM doctor_hospital_memberships m
            JOIN doctor_profiles d ON d.id=m.doctor_id
            WHERE m.status='APPROVED' AND (EXISTS (SELECT 1 FROM availability_rules r WHERE r.membership_id=m.id) OR EXISTS (SELECT 1 FROM availability_exceptions e WHERE e.membership_id=m.id AND e.type='EXTRA_HOURS')) ORDER BY d.account_id,m.id
            """,Long.class);
        for(Long membershipId:memberships) transactions.executeWithoutResult(status->generateForMembership(membershipId));
    }

    private void generateForMembership(Long membershipId) {
        Long accountId=jdbc.queryForObject("SELECT d.account_id FROM doctor_hospital_memberships m JOIN doctor_profiles d ON d.id=m.doctor_id WHERE m.id=?",Long.class,membershipId);
        jdbc.queryForObject("SELECT id FROM accounts WHERE id=? FOR UPDATE",Long.class,accountId);
        jdbc.update("""
            WITH candidates AS (
                SELECT DISTINCT d.id doctor_id,
                    (day::date+r.start_time+step*make_interval(mins=>r.slot_minutes)) AT TIME ZONE h.timezone AS starts,
                    (day::date+r.start_time+(step+1)*make_interval(mins=>r.slot_minutes)) AT TIME ZONE h.timezone AS ends,
                    m.id membership_id
                FROM availability_rules r JOIN doctor_hospital_memberships m ON m.id=r.membership_id
                JOIN doctor_profiles d ON d.id=m.doctor_id JOIN accounts a ON a.id=d.account_id
                JOIN hospitals h ON h.id=m.hospital_id
                CROSS JOIN LATERAL generate_series((now() AT TIME ZONE h.timezone)::date,
                    (now() AT TIME ZONE h.timezone)::date+?::integer,'1 day'::interval) AS days(day)
                CROSS JOIN LATERAL generate_series(0,
                    (extract(epoch from (r.end_time-r.start_time))/60/r.slot_minutes)::integer-1) AS steps(step)
                WHERE d.account_id=? AND m.status='APPROVED' AND m.id=? AND a.active AND a.is_verified AND h.status='ACTIVE'
                  AND extract(isodow from day)=r.weekday AND day::date>=r.valid_from
                  AND (r.valid_to IS NULL OR day::date<=r.valid_to)
                  AND day::date+r.start_time+(step+1)*make_interval(mins=>r.slot_minutes)<=day::date+r.end_time
            ), eligible AS (
                SELECT c.* FROM candidates c WHERE c.starts>now()
                AND NOT EXISTS (SELECT 1 FROM availability_exceptions e WHERE e.membership_id=c.membership_id
                    AND e.type='LEAVE' AND e.starts_at<c.ends AND e.ends_at>c.starts)
                AND NOT EXISTS (SELECT 1 FROM availability_slots s WHERE s.doctor_id=c.doctor_id
                    AND NOT s.withdrawn AND s.start_time<(c.ends AT TIME ZONE 'UTC') AND s.end_time>(c.starts AT TIME ZONE 'UTC'))
            ), reopened AS (
                UPDATE availability_slots l SET withdrawn=false FROM eligible c
                WHERE l.doctor_id=c.doctor_id AND l.withdrawn AND l.membership_id=c.membership_id AND l.start_time=c.starts AT TIME ZONE 'UTC'
                    AND l.end_time=c.ends AT TIME ZONE 'UTC'
                RETURNING l.doctor_id,l.start_time,l.end_time
            )
            INSERT INTO availability_slots(doctor_id,start_time,end_time,booked,withdrawn,membership_id)
            SELECT c.doctor_id,c.starts AT TIME ZONE 'UTC',c.ends AT TIME ZONE 'UTC',false,false,c.membership_id
            FROM eligible c WHERE NOT EXISTS(SELECT 1 FROM reopened r WHERE r.doctor_id=c.doctor_id
                AND r.start_time=c.starts AT TIME ZONE 'UTC' AND r.end_time=c.ends AT TIME ZONE 'UTC')
            """,properties.booking().horizonDays(),accountId,membershipId);
        // Generate extra-hour exceptions after weekly rules, so existing slots take precedence.
        jdbc.update("""
            WITH candidates AS (
                SELECT DISTINCT d.id doctor_id,m.id membership_id,g.starts,
                    g.starts+make_interval(mins=>?) ends
                FROM availability_exceptions e JOIN doctor_hospital_memberships m ON m.id=e.membership_id
                JOIN doctor_profiles d ON d.id=m.doctor_id JOIN accounts a ON a.id=d.account_id
                CROSS JOIN LATERAL generate_series(e.starts_at,e.ends_at-make_interval(mins=>?),
                    make_interval(mins=>?)) AS g(starts)
                WHERE e.type='EXTRA_HOURS' AND d.account_id=? AND m.status='APPROVED' AND m.id=? AND a.active AND a.is_verified
                  AND EXISTS(SELECT 1 FROM hospitals h WHERE h.id=m.hospital_id AND h.status='ACTIVE')
            )
            INSERT INTO availability_slots(doctor_id,start_time,end_time,booked,withdrawn,membership_id)
            SELECT c.doctor_id,c.starts AT TIME ZONE 'UTC',c.ends AT TIME ZONE 'UTC',false,false,c.membership_id FROM candidates c
            WHERE c.starts>now() AND c.starts<=now()+make_interval(days=>?)
            AND NOT EXISTS (SELECT 1 FROM availability_exceptions e WHERE e.membership_id=c.membership_id
                    AND e.type='LEAVE' AND e.starts_at<c.ends AND e.ends_at>c.starts)
            AND NOT EXISTS (SELECT 1 FROM availability_slots s WHERE s.doctor_id=c.doctor_id
                    AND s.start_time<(c.ends AT TIME ZONE 'UTC') AND s.end_time>(c.starts AT TIME ZONE 'UTC'))
            """,properties.booking().defaultSlotMinutes(),properties.booking().defaultSlotMinutes(),
                properties.booking().defaultSlotMinutes(),accountId,membershipId,properties.booking().horizonDays());
    }
}
