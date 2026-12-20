package com.learning.carelink.hospital.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.ClinicalScope;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportingService {
    private final JdbcTemplate jdbc;
    public record Daily(LocalDate date,long appointments,long completed,long noShows,String revenue) {}
    public record AuditEntry(UUID id,String role,String action,String entityType,UUID entityId,Instant occurredAt) {}

    @Transactional(readOnly=true)
    public PageResponse<Daily> days(Account admin,LocalDate from,LocalDate to,int page,int size) {
        if(to.isBefore(from)||java.time.temporal.ChronoUnit.DAYS.between(from,to)>366)
            throw new IllegalArgumentException("Choose a date range of at most one year.");
        String hospital=assigned(admin);
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("""
            SELECT count(DISTINCT (a.starts_at AT TIME ZONE h.timezone)::date)
            FROM appointments a JOIN hospitals h ON h.id=a.hospital_id
            WHERE a.hospital_id=? AND (a.starts_at AT TIME ZONE h.timezone)::date BETWEEN ? AND ?
            """,Long.class,hospital,from,to);
        var items=jdbc.query("""
            SELECT (a.starts_at AT TIME ZONE h.timezone)::date AS day,count(*),
                count(*) FILTER (WHERE a.status='COMPLETED'),count(*) FILTER (WHERE a.status='NO_SHOW'),
                coalesce(sum(i.total) FILTER (WHERE i.status='PAID'),0)
            FROM appointments a JOIN hospitals h ON h.id=a.hospital_id
            LEFT JOIN invoices i ON i.appointment_id=a.id
            WHERE a.hospital_id=? AND (a.starts_at AT TIME ZONE h.timezone)::date BETWEEN ? AND ?
            GROUP BY day ORDER BY day DESC LIMIT ? OFFSET ?
            """,(rs,i)->new Daily(rs.getObject(1,LocalDate.class),rs.getLong(2),rs.getLong(3),rs.getLong(4),rs.getBigDecimal(5).toPlainString()),
            hospital,from,to,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional(readOnly=true)
    public String csv(Account admin,LocalDate from,LocalDate to) {
        StringBuilder csv=new StringBuilder("date,appointments,completed,noShows,demoRevenueINR\n");
        int page=0;
        PageResponse<Daily> result;
        do {
            result=days(admin,from,to,page++,100);
            for(Daily row:result.content()) csv.append(row.date()).append(',').append(row.appointments()).append(',')
                .append(row.completed()).append(',').append(row.noShows()).append(',').append(row.revenue()).append('\n');
        } while(page<result.totalPages());
        return csv.toString();
    }

    public PageResponse<AuditEntry> audit(Account actor,String action,String entityType,int page,int size) {
        boolean platform=actor.isMasterAdmin()&&actor.isActive();
        String hospital=platform?null:assigned(actor);
        var request=PageResponse.request(page,size,Sort.unsorted());
        String filters=" WHERE (? OR hospital_id=?) AND (?::varchar IS NULL OR action=?) AND (?::varchar IS NULL OR entity_type=?)";
        Object[] parameters={platform,hospital,action,action,entityType,entityType};
        long total=jdbc.queryForObject("SELECT count(*) FROM audit_log"+filters,Long.class,parameters);
        var items=jdbc.query("SELECT public_id,role,action,entity_type,entity_id,occurred_at FROM audit_log"+filters
            +" ORDER BY occurred_at DESC,id DESC LIMIT ? OFFSET ?",
            (rs,i)->new AuditEntry(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getObject(5,UUID.class),rs.getObject(6,java.time.OffsetDateTime.class).toInstant()),
            platform,hospital,action,action,entityType,entityType,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    private static String assigned(Account admin) {
        String id=ClinicalScope.hospital(admin);
        if(id==null) throw new org.springframework.security.access.AccessDeniedException("Hospital assignment required.");
        return id;
    }
}
