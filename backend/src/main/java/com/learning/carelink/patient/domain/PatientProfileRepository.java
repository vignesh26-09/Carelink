package com.learning.carelink.patient.domain;

import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.patient.domain.PatientProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface PatientProfileRepository extends JpaRepository<PatientProfile ,Long> {
   Optional <PatientProfile> findByAccountId(Long accountId);
   @org.springframework.data.jpa.repository.Query("""
        select p from PatientProfile p where exists (
           select a.id from Appointment a where a.patient.id=p.id and
             ((:hospitalId is null and a.hospitalId is null) or a.hospitalId=:hospitalId))
        """)
   org.springframework.data.domain.Page<PatientProfile> findByVisitHospital(
       @org.springframework.data.repository.query.Param("hospitalId") String hospitalId,
       org.springframework.data.domain.Pageable pageable);
   boolean existsByAccountId(Long accountId);

}
