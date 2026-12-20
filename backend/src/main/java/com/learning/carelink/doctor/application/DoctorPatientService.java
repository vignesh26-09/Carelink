package com.learning.carelink.doctor.application;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DoctorPatientService {
    private final JdbcTemplate jdbc;
    public record Patient(UUID id,String fullName,Instant lastVisit) {}
    public record Visit(UUID id,String status,Instant startsAt,String diagnosis) {}
    public record QueueItem(UUID id,String patientName,String dependentName,Instant startsAt,String status,String mode) {}

    public PageResponse<Patient> patients(long doctorAccount,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("""
            SELECT count(DISTINCT a.patient_id) FROM appointments a JOIN doctor_profiles d ON d.id=a.doctor_id
            WHERE d.account_id=? AND a.status IN ('IN_PROGRESS','COMPLETED')
            """,Long.class,doctorAccount);
        var rows=jdbc.query("""
            SELECT p.public_id,p.full_name,max(a.starts_at) FROM appointments a
            JOIN patient_profiles p ON p.id=a.patient_id JOIN doctor_profiles d ON d.id=a.doctor_id
            WHERE d.account_id=? AND a.status IN ('IN_PROGRESS','COMPLETED')
            GROUP BY p.public_id,p.full_name ORDER BY max(a.starts_at) DESC NULLS LAST,p.public_id LIMIT ? OFFSET ?
            """,(rs,i)->new Patient(rs.getObject(1,UUID.class),rs.getString(2),instant(rs,3)),doctorAccount,size,request.getOffset());
        return new PageResponse<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    public PageResponse<Visit> history(long doctorAccount,UUID patient,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("""
            SELECT count(*) FROM appointments a JOIN doctor_profiles d ON d.id=a.doctor_id
            JOIN patient_profiles p ON p.id=a.patient_id
            WHERE d.account_id=? AND p.public_id=? AND a.status IN ('IN_PROGRESS','COMPLETED')
            """,Long.class,doctorAccount,patient);
        if(total==0) throw new ResourceNotFoundException("Patient history not found.");
        var rows=jdbc.query("""
            SELECT a.public_id,a.status,a.starts_at,c.diagnosis FROM appointments a JOIN doctor_profiles d ON d.id=a.doctor_id
            JOIN patient_profiles p ON p.id=a.patient_id LEFT JOIN consultations c ON c.appointment_id=a.id
            WHERE d.account_id=? AND p.public_id=? AND a.status IN ('IN_PROGRESS','COMPLETED')
            ORDER BY a.starts_at DESC NULLS LAST,a.id DESC LIMIT ? OFFSET ?
            """,(rs,i)->new Visit(rs.getObject(1,UUID.class),rs.getString(2),instant(rs,3),rs.getString(4)),
            doctorAccount,patient,size,request.getOffset());
        return new PageResponse<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    public PageResponse<QueueItem> today(long doctorAccount,int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        String scope="""
            FROM appointments a JOIN doctor_profiles d ON d.id=a.doctor_id JOIN patient_profiles p ON p.id=a.patient_id
            LEFT JOIN dependents dep ON dep.id=a.dependent_id LEFT JOIN hospitals h ON h.id=a.hospital_id
            WHERE d.account_id=? AND a.status IN ('PENDING','REQUESTED','CONFIRMED','CHECKED_IN','IN_PROGRESS')
            AND (a.starts_at AT TIME ZONE coalesce(h.timezone,'Asia/Kolkata'))::date =
                (now() AT TIME ZONE coalesce(h.timezone,'Asia/Kolkata'))::date
            """;
        long total=jdbc.queryForObject("SELECT count(*) "+scope,Long.class,doctorAccount);
        var rows=jdbc.query("SELECT a.public_id,p.full_name,dep.full_name,a.starts_at,a.workflow_status,a.mode "+scope+
            " ORDER BY a.starts_at,a.id LIMIT ? OFFSET ?",
            (rs,i)->new QueueItem(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),instant(rs,4),rs.getString(5),rs.getString(6)),
            doctorAccount,size,request.getOffset());
        return new PageResponse<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }
    private static Instant instant(java.sql.ResultSet rs,int column) throws java.sql.SQLException {
        var time=rs.getObject(column,java.time.OffsetDateTime.class);
        return time==null?null:time.toInstant();
    }
}
