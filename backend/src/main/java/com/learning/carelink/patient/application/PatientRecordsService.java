package com.learning.carelink.patient.application;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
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
public class PatientRecordsService {
    private final JdbcTemplate jdbc;
    public enum Category { ALLERGY, CONDITION, MEDICATION, OTHER }
    public enum RequestKind { EXPORT, DELETION }
    public record History(UUID id,LocalDate date,Category category,String description) {}
    public record DataRequest(UUID id,RequestKind kind,String status,Instant requestedAt) {}

    public record TimelineItem(UUID id,String type,LocalDate date,String title) {}

    public PageResponse<TimelineItem> timeline(long accountId,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        String records="""
            SELECT e.public_id id,'HISTORY' type,e.entry_date date,e.category title
                FROM patient_history_entries e JOIN patient_profiles p ON p.id=e.patient_id WHERE p.account_id=?
            UNION ALL
            SELECT a.public_id,'CONSULTATION',(coalesce(c.ended_at,c.started_at,a.starts_at) AT TIME ZONE 'UTC')::date,'Consultation'
                FROM consultations c JOIN appointments a ON a.id=c.appointment_id
                JOIN patient_profiles p ON p.id=a.patient_id WHERE p.account_id=?
            """;
        long total=jdbc.queryForObject("SELECT count(*) FROM ("+records+") timeline",Long.class,accountId,accountId);
        var rows=jdbc.query("SELECT id,type,date,title FROM ("+records+") timeline ORDER BY date DESC NULLS LAST,id LIMIT ? OFFSET ?",
            (rs,i)->new TimelineItem(rs.getObject(1,UUID.class),rs.getString(2),rs.getObject(3,LocalDate.class),rs.getString(4)),
            accountId,accountId,size,request.getOffset());
        return new PageResponse<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    public PageResponse<History> history(long accountId,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("""
            SELECT count(*) FROM patient_history_entries e JOIN patient_profiles p ON p.id=e.patient_id WHERE p.account_id=?
            """,Long.class,accountId);
        var items=jdbc.query("""
            SELECT e.public_id,e.entry_date,e.category,e.description FROM patient_history_entries e
            JOIN patient_profiles p ON p.id=e.patient_id WHERE p.account_id=? ORDER BY e.entry_date DESC,e.id DESC LIMIT ? OFFSET ?
            """,this::history,accountId,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public History addHistory(long accountId,LocalDate date,Category category,String description) {
        return jdbc.query("""
            INSERT INTO patient_history_entries(patient_id,entry_date,category,description)
            SELECT id,?,?,? FROM patient_profiles WHERE account_id=?
            RETURNING public_id,entry_date,category,description
            """,this::history,date,category.name(),description.strip(),accountId).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Patient profile not found."));
    }

    @Transactional
    public History updateHistory(long accountId,UUID id,LocalDate date,Category category,String description) {
        return jdbc.query("""
            UPDATE patient_history_entries e SET entry_date=?,category=?,description=?
            FROM patient_profiles p WHERE e.patient_id=p.id AND p.account_id=? AND e.public_id=?
            RETURNING e.public_id,e.entry_date,e.category,e.description
            """,this::history,date,category.name(),description.strip(),accountId,id).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("History entry not found."));
    }

    @Transactional
    public void deleteHistory(long accountId,UUID id) {
        if(jdbc.update("""
            DELETE FROM patient_history_entries e USING patient_profiles p
            WHERE e.patient_id=p.id AND p.account_id=? AND e.public_id=?
            """,accountId,id)==0) throw new ResourceNotFoundException("History entry not found.");
    }

    @Transactional
    public DataRequest request(long accountId,RequestKind kind) {
        jdbc.queryForObject("SELECT id FROM accounts WHERE id=? FOR UPDATE",Long.class,accountId);
        var pending=jdbc.query("""
            SELECT public_id,kind,status,requested_at FROM patient_data_requests
            WHERE account_id=? AND kind=? AND status IN ('REQUESTED','PROCESSING')
            """,this::dataRequest,accountId,kind.name());
        if(!pending.isEmpty()) return pending.getFirst();
        return jdbc.queryForObject("""
            INSERT INTO patient_data_requests(account_id,kind) VALUES(?,?)
            RETURNING public_id,kind,status,requested_at
            """,this::dataRequest,accountId,kind.name());
    }

    public PageResponse<DataRequest> requests(long accountId,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM patient_data_requests WHERE account_id=?",Long.class,accountId);
        var items=jdbc.query("""
            SELECT public_id,kind,status,requested_at FROM patient_data_requests WHERE account_id=?
            ORDER BY requested_at DESC,id DESC LIMIT ? OFFSET ?
            """,this::dataRequest,accountId,size,request.getOffset());
        return new PageResponse<>(items,page,size,total,(int)Math.ceil((double)total/size));
    }

    private History history(java.sql.ResultSet rs,int row) throws java.sql.SQLException {
        return new History(rs.getObject(1,UUID.class),rs.getObject(2,LocalDate.class),Category.valueOf(rs.getString(3)),rs.getString(4));
    }
    private DataRequest dataRequest(java.sql.ResultSet rs,int row) throws java.sql.SQLException {
        return new DataRequest(rs.getObject(1,UUID.class),RequestKind.valueOf(rs.getString(2)),rs.getString(3),
            rs.getObject(4,java.time.OffsetDateTime.class).toInstant());
    }
}
