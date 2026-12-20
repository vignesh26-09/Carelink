package com.learning.carelink.scheduling.domain;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;

import com.learning.carelink.scheduling.domain.AvailabilitySlot;

import java.time.LocalDateTime;
import java.util.List;

public interface AvailabilitySlotRepository extends JpaRepository<AvailabilitySlot , Long > {
   @Query(value="""
       SELECT EXISTS (SELECT 1 FROM availability_slots l JOIN doctor_profiles d ON d.id=l.doctor_id
          JOIN accounts a ON a.id=d.account_id LEFT JOIN slots s ON s.legacy_slot_id=l.id
          LEFT JOIN doctor_hospital_memberships m ON m.id=s.membership_id
          WHERE l.id=:id AND ((a.hospital_id IS NULL AND s.id IS NULL)
               OR (m.status='APPROVED' AND m.hospital_id=a.hospital_id AND s.status='OPEN')))
       """,nativeQuery=true)
   boolean hasBookableMembership(@Param("id") Long id);
   Optional<AvailabilitySlot> findFirstByDoctorIdAndStartTimeAndEndTimeAndWithdrawnTrueOrderByIdAsc(Long doctorId, LocalDateTime start, LocalDateTime end);
   @Query(value="SELECT EXISTS(SELECT 1 FROM slots WHERE legacy_slot_id=:id AND hospital_id=:hospital)",nativeQuery=true)
   boolean belongsToHospital(@Param("id") Long id,@Param("hospital") String hospital);
   Optional<AvailabilitySlot> findByPublicId(java.util.UUID publicId);
   @Lock(LockModeType.PESSIMISTIC_WRITE)
   @Query("SELECT slot FROM AvailabilitySlot slot WHERE slot.id = :id")
   Optional<AvailabilitySlot> findByIdForUpdate(@Param("id") Long id);
   List<AvailabilitySlot> findByDoctorIdAndBookedFalse(Long doctorId);
   org.springframework.data.domain.Page<AvailabilitySlot> findByDoctorId(Long doctorId, org.springframework.data.domain.Pageable pageable);
   @Query("""
     select s from AvailabilitySlot s join s.doctor d join d.account a
     where d.id=:doctorId and not s.booked and not s.withdrawn and s.startTime>:now
       and a.active and a.verified and a.doctorApproved
     """)
   org.springframework.data.domain.Page<AvailabilitySlot> findOpen(@Param("doctorId") Long doctorId, @Param("now") LocalDateTime now, org.springframework.data.domain.Pageable pageable);
   @Query("""
            SELECT COUNT(a) > 0
            FROM AvailabilitySlot a
            WHERE a.doctor.id = :doctorId
            AND a.withdrawn = false
            AND a.startTime < :end
            AND a.endTime > :start
            """)
    boolean existsOverlapping(
            @Param("doctorId") Long doctorId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );
}
