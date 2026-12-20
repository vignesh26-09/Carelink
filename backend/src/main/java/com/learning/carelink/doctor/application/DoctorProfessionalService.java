package com.learning.carelink.doctor.application;

import com.learning.carelink.account.application.ProfileManagementService;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.common.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DoctorProfessionalService {
    private final JdbcTemplate jdbc;
    private final com.learning.carelink.common.security.DataCipher cipher;
    private final ProfileManagementService profiles;
    private final jakarta.persistence.EntityManager entities;
    public record ProfessionalProfile(UUID id,String name,String specialty,String registrationNumber,String qualifications,
        List<String> languages,String bio,String photo,Integer experience,String fee) {}

    public ProfessionalProfile profile(long accountId) {
        return jdbc.query("""
            SELECT public_id,full_name,specialization,registration_number,qualifications,languages,bio,photo,years_of_experience,
                consultation_fee FROM doctor_profiles WHERE account_id=?
            """,(rs,i)->new ProfessionalProfile(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),cipher.decrypt(rs.getString(4),"doctor-registration"),
                rs.getString(5),java.util.Arrays.asList((String[])rs.getArray(6).getArray()),rs.getString(7),rs.getString(8),
                rs.getObject(9,Integer.class),rs.getBigDecimal(10).toPlainString()),accountId).stream().findFirst()
            .orElseThrow(()->new ResourceNotFoundException("Doctor profile not found."));
    }

    @Transactional
    public ProfessionalProfile update(AccountUserDetails user,String name,String specialty,String registration,String qualifications,
        List<String> languages,String bio,String photo,Integer experience,BigDecimal fee,String phone) {
        profiles.updateDoctor(user,new ProfileManagementService.DoctorDetails(name,specialty,experience,fee,registration,phone,
            qualifications==null?null:qualifications.substring(0,Math.min(160,qualifications.length()))));
        entities.flush();
        jdbc.update("""
            UPDATE doctor_profiles SET qualifications=?,languages=string_to_array(?,','),bio=?,photo=? WHERE account_id=?
            """,qualifications,String.join(",",languages),bio,photo,user.getAccount().getId());
        return profile(user.getAccount().getId());
    }
}
