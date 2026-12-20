package com.learning.carelink.common.security;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.account.domain.Role;
import java.util.Objects;
import org.springframework.security.access.AccessDeniedException;

/** Existing unassigned clinic administrators are confined to the legacy unassigned queue. */
public final class ClinicalScope {
    private ClinicalScope() {}

    public static String hospital(Account administrator) {
        if (administrator.getRole() != Role.CLINIC_ADMIN || administrator.isMasterAdmin() || !administrator.isActive()) {
            throw new AccessDeniedException("Clinical access requires a hospital administrator.");
        }
        return administrator.getHospitalId();
    }

    public static String staffHospital(Account staff) {
        if (staff.getRole()!=Role.STAFF || staff.getHospitalId()==null || !staff.isActive())
            throw new AccessDeniedException("Front-desk access requires a hospital assignment.");
        return staff.getHospitalId();
    }

    public static void requireDoctor(Account administrator, Account doctor) {
        if (!Objects.equals(hospital(administrator), doctor.getHospitalId())) {
            throw new AccessDeniedException("This doctor belongs to another hospital.");
        }
    }
}
