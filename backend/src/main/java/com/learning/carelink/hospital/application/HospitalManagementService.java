package com.learning.carelink.hospital.application;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.common.security.ClinicalScope;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class HospitalManagementService {
    private final JdbcTemplate jdbc;
    public record Hospital(UUID id,String slug,String name,String address,String focus,String phone,String timezone,String status) {}
    public record Department(UUID id,String name,String description) {}

    public PageResponse<Hospital> hospitals(int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM hospitals",Long.class);
        var rows=jdbc.query("""
            SELECT public_id,slug,name,coalesce(address,place),focus,phone,timezone,status FROM hospitals
            ORDER BY name,id LIMIT ? OFFSET ?
            """,this::mapHospital,size,request.getOffset());
        return new PageResponse<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    public Hospital hospital(UUID id) {
        return jdbc.query("""
            SELECT public_id,slug,name,coalesce(address,place),focus,phone,timezone,status FROM hospitals WHERE public_id=?
            """,this::mapHospital,id).stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Hospital not found."));
    }

    @Transactional
    public Hospital create(String name,String address,String focus,String phone,String timezone) {
        validateZone(timezone);
        UUID id=UUID.randomUUID();
        jdbc.update("""
            INSERT INTO hospitals(id,public_id,name,place,address,focus,phone,timezone)
            VALUES(?,?,?,?,?,?,?,?)
            """,id.toString(),id,name.strip(),address.strip(),address.strip(),focus.strip(),phone,timezone);
        return hospital(id);
    }

    @Transactional
    public Hospital update(UUID id,String name,String address,String focus,String phone,String timezone) {
        validateZone(timezone);
        if(jdbc.update("UPDATE hospitals SET name=?,place=?,address=?,focus=?,phone=?,timezone=? WHERE public_id=?",
                name.strip(),address.strip(),address.strip(),focus.strip(),phone,timezone,id)==0)
            throw new ResourceNotFoundException("Hospital not found.");
        return hospital(id);
    }

    @Transactional
    public Hospital setActive(UUID id,boolean active) {
        if(jdbc.update("UPDATE hospitals SET status=? WHERE public_id=?",active?"ACTIVE":"INACTIVE",id)==0)
            throw new ResourceNotFoundException("Hospital not found.");
        return hospital(id);
    }

    public String activeInternalId(UUID id) {
        return jdbc.query("SELECT id FROM hospitals WHERE public_id=? AND status='ACTIVE'",(rs,i)->rs.getString(1),id)
            .stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Active hospital not found."));
    }

    public Hospital ownHospital(Account admin) {
        UUID id=jdbc.queryForObject("SELECT public_id FROM hospitals WHERE id=?",UUID.class,scope(admin));
        return hospital(id);
    }

    @Transactional
    public Hospital updateOwnHospital(Account admin,String name,String address,String focus,String phone,String timezone) {
        return update(ownHospital(admin).id(),name,address,focus,phone,timezone);
    }

    public PageResponse<Department> departments(Account admin,int page,int size) {
        String hospital=scope(admin);
        var request=PageResponse.request(page,size,Sort.unsorted());
        long total=jdbc.queryForObject("SELECT count(*) FROM departments WHERE hospital_id=?",Long.class,hospital);
        var rows=jdbc.query("SELECT public_id,name,description FROM departments WHERE hospital_id=? ORDER BY name,id LIMIT ? OFFSET ?",
                this::department,hospital,size,request.getOffset());
        return new PageResponse<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    @Transactional
    public Department createDepartment(Account admin,String name,String description) {
        return jdbc.queryForObject("""
            INSERT INTO departments(hospital_id,name,description) VALUES(?,?,?) RETURNING public_id,name,description
            """,this::department,scope(admin),name.strip(),description);
    }

    @Transactional
    public Department updateDepartment(Account admin,UUID id,String name,String description) {
        return jdbc.query("""
            UPDATE departments SET name=?,description=? WHERE public_id=? AND hospital_id=?
            RETURNING public_id,name,description
            """,this::department,name.strip(),description,id,scope(admin)).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Department not found."));
    }

    @Transactional
    public void deleteDepartment(Account admin,UUID id) {
        if(jdbc.update("DELETE FROM departments WHERE public_id=? AND hospital_id=?",id,scope(admin))==0)
            throw new ResourceNotFoundException("Department not found.");
    }

    private static String scope(Account admin) {
        String hospital=ClinicalScope.hospital(admin);
        if(hospital==null) throw new org.springframework.security.access.AccessDeniedException("Hospital assignment required.");
        return hospital;
    }

    private static void validateZone(String timezone) {
        try { ZoneId.of(timezone); } catch(java.time.DateTimeException ex) { throw new IllegalArgumentException("Invalid hospital timezone."); }
    }

    private Hospital mapHospital(java.sql.ResultSet rs,int row) throws java.sql.SQLException {
        return new Hospital(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8));
    }
    private Department department(java.sql.ResultSet rs,int row) throws java.sql.SQLException {
        return new Department(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3));
    }
}
