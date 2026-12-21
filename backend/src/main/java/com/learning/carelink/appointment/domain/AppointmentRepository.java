package com.learning.carelink.appointment.domain;
import org.springframework.data.jpa.repository.JpaRepository;
import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.appointment.domain.AppointmentStatus;

import java.util.List;
public interface AppointmentRepository extends JpaRepository<Appointment ,Long>{
    java.util.Optional<Appointment> findByPublicId(java.util.UUID publicId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"patient","patient.account","doctor","doctor.account","slot","invoice"})
    org.springframework.data.domain.Page<Appointment> findByPatientAccountId(Long accountId, org.springframework.data.domain.Pageable pageable);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"patient","patient.account","doctor","doctor.account","slot","invoice"})
    org.springframework.data.domain.Page<Appointment> findByDoctorAccountId(Long accountId, org.springframework.data.domain.Pageable pageable);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from Appointment a where a.id = :id")
    java.util.Optional<Appointment> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"patient","patient.account","doctor","doctor.account","slot","invoice"})
    org.springframework.data.domain.Page<Appointment> findByPatientId(Long patientId, org.springframework.data.domain.Pageable pageable);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"patient","patient.account","doctor","doctor.account","slot","invoice"})
    org.springframework.data.domain.Page<Appointment> findByDoctorId(Long doctorId, org.springframework.data.domain.Pageable pageable);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"patient","patient.account","doctor","doctor.account","slot","invoice"})
    org.springframework.data.domain.Page<Appointment> findByHospitalId(String hospitalId, org.springframework.data.domain.Pageable pageable);
    @org.springframework.data.jpa.repository.Query("""
        select (count(a)>0) from Appointment a where a.patient.id=:patientId and a.hospitalId is null
          and not exists (select b.id from Appointment b where b.patient.id=:patientId and b.hospitalId is not null)
        """)
    boolean existsPatientInLegacyQueueOnly(@org.springframework.data.repository.query.Param("patientId") Long patientId);
    List<Appointment> findByPatientAccountId(Long accountId);
    List<Appointment> findByDoctorId(Long doctorId);
    List<Appointment>findByDoctorIdAndStatus(Long doctorId , AppointmentStatus status  );
    Long countByPatientIdAndStatus(Long patientId , AppointmentStatus status);

    @org.springframework.data.jpa.repository.Query("""
        select a.id from Appointment a where a.status in
            (com.learning.carelink.appointment.domain.AppointmentStatus.PENDING,com.learning.carelink.appointment.domain.AppointmentStatus.REQUESTED)
            and a.requestedAt is not null and a.requestedAt < :deadline order by a.requestedAt
        """)
    List<Long> expiredConfirmationCandidates(@org.springframework.data.repository.query.Param("deadline") java.time.Instant deadline,
            org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Query("""
        select a.id from Appointment a where a.status=com.learning.carelink.appointment.domain.AppointmentStatus.CONFIRMED
            and a.slot.startTime < :deadline order by a.slot.startTime
        """)
    List<Long> noShowCandidates(@org.springframework.data.repository.query.Param("deadline") java.time.LocalDateTime deadline,
            org.springframework.data.domain.Pageable pageable);

    interface ImpactCounts {
        long getPatientsConsulted();
        long getCompletedConsultations();
    }

    @org.springframework.data.jpa.repository.Query("""
            select count(distinct a.patient.id) as patientsConsulted, count(a) as completedConsultations
            from Appointment a
            where a.status = :status
            """)
    ImpactCounts countImpactByStatus(@org.springframework.data.repository.query.Param("status") AppointmentStatus status);
}
