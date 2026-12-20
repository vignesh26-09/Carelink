package com.learning.carelink.storage.domain;

import com.learning.carelink.storage.domain.DoctorCertificate;
import java.util.Collection;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DoctorCertificateRepository extends JpaRepository<DoctorCertificate, Long> {
    @Query("select c.accountId from DoctorCertificate c where c.accountId in :accountIds")
    Set<Long> uploadedFor(Collection<Long> accountIds);
}
