package com.learning.carelink.scheduling.application;

import com.learning.carelink.scheduling.domain.AvailabilitySlot;
import com.learning.carelink.scheduling.domain.AvailabilitySlotRepository;
import java.util.*;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SlotAccessService {
    private final AvailabilitySlotRepository repository;

    public Optional<AvailabilitySlot> findByIdForUpdate(Long id) { return repository.findByIdForUpdate(id); }
    public Optional<AvailabilitySlot> findByPublicId(UUID id) { return repository.findByPublicId(id); }
    public boolean supportsMode(Long id,String mode) { return repository.supportsMode(id,mode); }
    public java.math.BigDecimal feeForSlot(Long id) { return repository.feeForSlot(id); }
    public boolean belongsToHospital(Long id,String hospital) { return repository.belongsToHospital(id,hospital); }
    public boolean hasBookableMembership(Long id) { return repository.hasBookableMembership(id); }
    public AvailabilitySlot save(AvailabilitySlot slot) { return repository.save(slot); }
    public Page<AvailabilitySlot> findOpen(Long doctorId,java.time.LocalDateTime now,Pageable page) {
        return repository.findOpen(doctorId,now,page);
    }
    public Page<AvailabilitySlot> findOpenForMembership(Long doctorId,UUID membershipId,java.time.LocalDateTime now,Pageable page) {
        return repository.findOpenForMembership(doctorId,membershipId,now,page);
    }
    public Page<AvailabilitySlot> findOpenForOriginalMembership(Long doctorId,Long membershipId,java.time.LocalDateTime now,Pageable page) {
        return repository.findOpenForOriginalMembership(doctorId,membershipId,now,page);
    }
    public Page<AvailabilitySlot> findOpenForHospital(UUID doctorId,String hospital,java.time.LocalDateTime now,Pageable page) {
        return repository.findOpenForHospital(doctorId,hospital,now,page);
    }
}
