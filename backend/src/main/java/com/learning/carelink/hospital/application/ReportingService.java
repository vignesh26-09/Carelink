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
    public record AuditEntry(UUID id,UUID actorId,String role,String action,String entityType,UUID entityId,Instant occurredAt) {}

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

    public PageResponse<AuditEntry> audit(Account actor,String action,String entityType,UUID actorId,UUID entityId,Instant from,Instant to,int page,int size) {
        boolean platform=actor.isMasterAdmin()&&actor.isActive();
        String hospital=platform?null:assigned(actor);
        var request=PageResponse.request(page,size,Sort.unsorted());
        if(from!=null && to!=null && to.isBefore(from)) throw new IllegalArgumentException("Choose a valid date range.");
        String filters=" WHERE (? OR l.hospital_id=?) AND (?::varchar IS NULL OR l.action=?) AND (?::varchar IS NULL OR l.entity_type=?) AND (?::uuid IS NULL OR a.public_id=?) AND (?::uuid IS NULL OR l.entity_id=?) AND (?::timestamptz IS NULL OR l.occurred_at>=?) AND (?::timestamptz IS NULL OR l.occurred_at<?)";
        var start=from==null?null:java.sql.Timestamp.from(from);var end=to==null?null:java.sql.Timestamp.from(to);
        Object[] parameters={platform,hospital,action,action,entityType,entityType,actorId,actorId,entityId,entityId,start,start,end,end};
        String join=" FROM audit_log l LEFT JOIN accounts a ON a.id=l.actor_id";
        long total=jdbc.queryForObject("SELECT count(*)"+join+filters,Long.class,parameters);
        var args=new java.util.ArrayList<>(java.util.Arrays.asList(parameters));args.add(size);args.add(request.getOffset());
        var items=jdbc.query("SELECT l.public_id,a.public_id,l.role,l.action,l.entity_type,l.entity_id,l.occurred_at"+join+filters
            +" ORDER BY l.occurred_at DESC,l.id DESC LIMIT ? OFFSET ?",
            (rs,i)->new AuditEntry(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3),rs.getString(4),rs.getString(5),
                rs.getObject(6,UUID.class),rs.getObject(7,java.time.OffsetDateTime.class).toInstant()),args.toArray());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    public String auditCsv(Account admin,Instant from,Instant to) {
        assigned(admin);
        if(to.isBefore(from)||java.time.Duration.between(from,to).toDays()>31) throw new IllegalArgumentException("Select at most 31 days for audit export.");
        StringBuilder csv=new StringBuilder("id,actorId,role,action,entityType,entityId,occurredAt\n");
        for(int page=0;page<100;page++) {
            var rows=audit(admin,null,null,null,null,from,to,page,100);
            if(rows.totalElements()>10000) throw new IllegalArgumentException("Narrow the date range to 10,000 records or fewer.");
            for(AuditEntry row:rows.content()) csv.append(csv(row.id())).append(',').append(csv(row.actorId())).append(',').append(csv(row.role())).append(',')
                .append(csv(row.action())).append(',').append(csv(row.entityType())).append(',').append(csv(row.entityId())).append(',').append(csv(row.occurredAt())).append('\n');
            if(page+1>=rows.totalPages()) break;
        }
        return csv.toString();
    }
    private static String csv(Object value) {
        if(value==null) return "";
        String text=value.toString();if(!text.isEmpty() && "=+-@".indexOf(text.charAt(0))>=0) text="'"+text;
        return "\""+text.replace("\"","\"\"")+"\"";
    }

    private static String assigned(Account admin) {
        String id=ClinicalScope.hospital(admin);
        if(id==null) throw new org.springframework.security.access.AccessDeniedException("Hospital assignment required.");
        return id;
    }
}
