  package com.learning.carelink.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.learning.carelink.entity.DoctorProfile;
public interface DoctorProfileRepository extends JpaRepository<DoctorProfile, Long> {
    Optional<DoctorProfile> findByAccountId(Long accountId);

    boolean existsByAccountId(Long accountId);
    List<DoctorProfile> findByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountHospitalIdOrderByFullNameAsc(String hospitalId);
    long countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrue();
    long countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrueAndAccountHospitalId(String hospitalId);

    @Query("select d.account.id from DoctorProfile d where d.id = :id")
    Optional<Long> findAccountId(@Param("id") Long id);
}
