package com.learning.carelink.account.application;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.hospital.application.HospitalManagementService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PlatformAdministratorService {
    private final JdbcTemplate jdbc;
    private final AccountAdministrationService administrators;
    private final HospitalManagementService hospitals;
    private final jakarta.persistence.EntityManager entities;
    public record Administrator(UUID id,String email,UUID hospitalId,boolean active) {}

    public PageResponse<Administrator> list(int page,int size) {
        var request=PageResponse.request(page,size,Sort.unsorted());
        long count=jdbc.queryForObject("SELECT count(*) FROM accounts WHERE role='CLINIC_ADMIN' AND NOT master_admin",Long.class);
        var result=jdbc.query("""
            SELECT a.public_id,a.email,h.public_id,a.active FROM accounts a LEFT JOIN hospitals h ON h.id=a.hospital_id
            WHERE a.role='CLINIC_ADMIN' AND NOT a.master_admin ORDER BY a.email,a.id LIMIT ? OFFSET ?
            """,this::view,size,request.getOffset());
        return new PageResponse<>(result,page,size,count,(int)Math.ceil((double)count/size));
    }

    @Transactional
    public Administrator create(String email,String password,UUID hospital) {
        var result=administrators.createAdministrator(new AccountAdministrationService.NewAdministrator(email,password,hospitals.activeInternalId(hospital)));
        entities.flush();
        return find(result.id());
    }

    @Transactional
    public Administrator assign(UUID id,UUID hospital) {
        long internal=internalId(id);
        administrators.assignHospital(internal,new AccountAdministrationService.HospitalAssignment(hospitals.activeInternalId(hospital)));
        entities.flush();
        return find(internal);
    }

    @Transactional
    public Administrator active(UUID id,boolean active) {
        long internal=internalId(id);
        administrators.setAdministratorActive(internal,new AccountAdministrationService.ActiveStatus(active));
        entities.flush();
        return find(internal);
    }

    private long internalId(UUID id) {
        return jdbc.query("SELECT id FROM accounts WHERE public_id=? AND role='CLINIC_ADMIN' AND NOT master_admin",
            (rs,i)->rs.getLong(1),id).stream().findFirst().orElseThrow(()->new ResourceNotFoundException("Administrator not found."));
    }
    private Administrator find(long id) {
        return jdbc.queryForObject("""
            SELECT a.public_id,a.email,h.public_id,a.active FROM accounts a LEFT JOIN hospitals h ON h.id=a.hospital_id WHERE a.id=?
            """,this::view,id);
    }
    private Administrator view(java.sql.ResultSet rs,int row) throws java.sql.SQLException {
        return new Administrator(rs.getObject(1,UUID.class),rs.getString(2),rs.getObject(3,UUID.class),rs.getBoolean(4));
    }
}
