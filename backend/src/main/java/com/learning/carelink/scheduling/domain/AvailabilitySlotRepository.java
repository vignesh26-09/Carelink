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
               OR (m.status='APPROVED' AND s.status='OPEN' AND EXISTS (SELECT 1 FROM hospitals h WHERE h.id=m.hospital_id AND h.status='ACTIVE'))))
       """,nativeQuery=true)
   boolean hasBookableMembership(@Param("id") Long id);
   Optional<AvailabilitySlot> findFirstByDoctorIdAndStartTimeAndEndTimeAndWithdrawnTrueOrderByIdAsc(Long doctorId, LocalDateTime start, LocalDateTime end);
   @Query(value="SELECT EXISTS(SELECT 1 FROM slots WHERE legacy_slot_id=:id AND hospital_id=:hospital)",nativeQuery=true)
   boolean belongsToHospital(@Param("id") Long id,@Param("hospital") String hospital);
   @Query(value="SELECT EXISTS(SELECT 1 FROM availability_slots l LEFT JOIN doctor_hospital_memberships m ON m.id=l.membership_id WHERE l.id=:id AND (:mode=ANY(coalesce(m.modes,ARRAY['IN_PERSON']))))",nativeQuery=true)
   boolean supportsMode(@Param("id") Long id,@Param("mode") String mode);
   @Query(value="SELECT coalesce(m.fee,d.consultation_fee) FROM availability_slots l JOIN doctor_profiles d ON d.id=l.doctor_id LEFT JOIN doctor_hospital_memberships m ON m.id=l.membership_id WHERE l.id=:id",nativeQuery=true)
   java.math.BigDecimal feeForSlot(@Param("id") Long id);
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
       and (s.membershipId is null and a.hospitalId is null or exists (select m.id from com.learning.carelink.doctor.domain.MembershipAccess m, com.learning.carelink.hospital.domain.Hospital h where m.id=s.membershipId and m.status='APPROVED' and h.id=m.hospitalId and h.status='ACTIVE'))
       and not exists (select h.slotId from CheckoutHold h where h.slotId=s.id and h.expiresAt>current_timestamp)
     """)
   org.springframework.data.domain.Page<AvailabilitySlot> findOpen(@Param("doctorId") Long doctorId, @Param("now") LocalDateTime now, org.springframework.data.domain.Pageable pageable);
   @Query("""
     select s from AvailabilitySlot s join s.doctor d join d.account a
     where d.id=:doctorId and not s.booked and not s.withdrawn and s.startTime>:now
       and a.active and a.verified and a.doctorApproved
       and (s.membershipId is null and a.hospitalId is null or exists (select m.id from com.learning.carelink.doctor.domain.MembershipAccess m, com.learning.carelink.hospital.domain.Hospital h where m.id=s.membershipId and m.status='APPROVED' and h.id=m.hospitalId and h.status='ACTIVE'))
       and exists (select m.id from com.learning.carelink.doctor.domain.MembershipAccess m where m.id=s.membershipId and m.publicId=:membershipId)
       and not exists (select h.slotId from CheckoutHold h where h.slotId=s.id and h.expiresAt>current_timestamp)
     """)
   org.springframework.data.domain.Page<AvailabilitySlot> findOpenForMembership(@Param("doctorId") Long doctorId,@Param("membershipId") java.util.UUID membershipId, @Param("now") LocalDateTime now, org.springframework.data.domain.Pageable pageable);
   @Query("""
     select s from AvailabilitySlot s join s.doctor d join d.account a
     where d.id=:doctorId and not s.booked and not s.withdrawn and s.startTime>:now
       and a.active and a.verified and a.doctorApproved
       and (s.membershipId is null and :membershipId is null and a.hospitalId is null or exists
         (select m.id from com.learning.carelink.doctor.domain.MembershipAccess m, com.learning.carelink.hospital.domain.Hospital h
          where m.id=s.membershipId and m.id=:membershipId and m.status='APPROVED' and h.id=m.hospitalId and h.status='ACTIVE'))
       and not exists (select h.slotId from CheckoutHold h where h.slotId=s.id and h.expiresAt>current_timestamp)
     """)
   org.springframework.data.domain.Page<AvailabilitySlot> findOpenForOriginalMembership(@Param("doctorId") Long doctorId,@Param("membershipId") Long membershipId,@Param("now") LocalDateTime now,org.springframework.data.domain.Pageable pageable);
   @Query("""
     select s from AvailabilitySlot s join s.doctor d join d.account a
     where d.publicId=:doctorId and not s.booked and not s.withdrawn and s.startTime>:now
       and a.active and a.verified and a.doctorApproved
       and exists (select m.id from com.learning.carelink.doctor.domain.MembershipAccess m, com.learning.carelink.hospital.domain.Hospital h
          where m.id=s.membershipId and m.hospitalId=:hospital and m.status='APPROVED' and h.id=m.hospitalId and h.status='ACTIVE')
       and not exists (select h.slotId from CheckoutHold h where h.slotId=s.id and h.expiresAt>current_timestamp)
     """)
   org.springframework.data.domain.Page<AvailabilitySlot> findOpenForHospital(@Param("doctorId") java.util.UUID doctorId,@Param("hospital") String hospital,@Param("now") LocalDateTime now,org.springframework.data.domain.Pageable pageable);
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
