package com.learning.carelink.common.security;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component("access")
@RequiredArgsConstructor
public class AccessEvaluator {
    private final TenantContext tenant;
    private final JdbcTemplate jdbc;

    public boolean canReadAppointment(UUID id) {
        var actor=tenant.actor();
        return switch(actor.getRole()) {
            case PATIENT -> exists("patient_profiles", "patient_id", actor.getId(), id);
            case DOCTOR -> exists("doctor_profiles", "doctor_id", actor.getId(), id);
            case STAFF,CLINIC_ADMIN -> tenant.hospital()!=null && Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM appointments WHERE public_id=? AND hospital_id=?)",Boolean.class,id,tenant.hospital()));
        };
    }
    private boolean exists(String table,String column,long actor,UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM appointments a JOIN "+table+" p ON p.id=a."+column+
                " WHERE a.public_id=? AND p.account_id=?)",Boolean.class,id,actor));
    }
}
