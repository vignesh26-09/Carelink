package com.learning.carelink.doctor.domain;

import com.learning.carelink.account.domain.Role;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.learning.carelink.doctor.domain.DoctorProfile;
public interface DoctorProfileRepository extends JpaRepository<DoctorProfile, Long> {
    @Query("""
        select d from DoctorProfile d join d.account a
        where a.active = true and a.verified = true and a.doctorApproved = true
          and a.role = com.learning.carelink.account.domain.Role.DOCTOR
        """)
    org.springframework.data.domain.Page<DoctorProfile> findDirectory(org.springframework.data.domain.Pageable pageable);
    org.springframework.data.domain.Page<DoctorProfile> findByAccountHospitalId(String hospitalId, org.springframework.data.domain.Pageable pageable);
    Optional<DoctorProfile> findByPublicId(java.util.UUID publicId);
    Optional<DoctorProfile> findByAccountId(Long accountId);

    boolean existsByAccountId(Long accountId);
    String PENDING_SCOPE = """
        FROM doctor_profiles d JOIN accounts a ON a.id=d.account_id
        WHERE NOT a.doctor_approved AND a.active
          AND NOT EXISTS (SELECT 1 FROM doctor_hospital_memberships m WHERE m.doctor_id=d.id
            AND m.hospital_id=a.hospital_id AND m.status IN ('REJECTED','SUSPENDED'))
        """;
    @Query(value="SELECT d.* "+PENDING_SCOPE+" AND a.hospital_id IS NOT DISTINCT FROM :hospitalId ORDER BY d.full_name,d.id",
        countQuery="SELECT count(*) "+PENDING_SCOPE+" AND a.hospital_id IS NOT DISTINCT FROM :hospitalId",nativeQuery=true)
    org.springframework.data.domain.Page<DoctorProfile> findByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountHospitalIdOrderByFullNameAsc(@Param("hospitalId") String hospitalId,org.springframework.data.domain.Pageable pageable);
    @Query(value="SELECT count(*) "+PENDING_SCOPE+" AND a.is_verified",nativeQuery=true)
    long countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrue();
    @Query(value="SELECT count(*) "+PENDING_SCOPE+" AND a.is_verified AND a.hospital_id IS NOT DISTINCT FROM :hospitalId",nativeQuery=true)
    long countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrueAndAccountHospitalId(@Param("hospitalId") String hospitalId);

    @Query(value="SELECT public_id FROM doctor_hospital_memberships WHERE doctor_id=:profileId AND hospital_id=:hospitalId",nativeQuery=true)
    Optional<java.util.UUID> membershipId(@Param("profileId") Long profileId,@Param("hospitalId") String hospitalId);
    @Query(value="SELECT status FROM doctor_hospital_memberships WHERE doctor_id=:profileId AND hospital_id=:hospitalId",nativeQuery=true)
    Optional<String> membershipStatus(@Param("profileId") Long profileId,@Param("hospitalId") String hospitalId);

    @Query("select d.account.id from DoctorProfile d where d.id = :id")
    Optional<Long> findAccountId(@Param("id") Long id);
}
