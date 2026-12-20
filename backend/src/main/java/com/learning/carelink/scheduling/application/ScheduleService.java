package com.learning.carelink.scheduling.application;

import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.doctor.application.DoctorProfileService;
import com.learning.carelink.notification.domain.PendingEmail;
import com.learning.carelink.scheduling.domain.AvailabilitySlotRepository;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.scheduling.domain.AvailabilitySlot;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.PendingEmail.Event;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.common.error.ResourceNotFoundException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ScheduleService {
    private final AccountAccessService accountRepository;
    private final DoctorProfileService doctorProfileRepository;
    private final AvailabilitySlotRepository availabilitySlotRepository;
    private final EmailNotifications notifications;

    @Transactional
    public void createSlot(String doctorEmail , LocalDateTime start ,LocalDateTime end){
        if (!start.isAfter(LocalDateTime.now())) throw new IllegalArgumentException("Choose a future time.");
        if(start.isAfter(end) || start.equals(end)){
            throw new IllegalArgumentException("Start time must be before end time");
        }
        Account account = accountRepository.findByEmailForUpdate(doctorEmail).orElseThrow(()-> new ResourceNotFoundException("Account not found"));
        DoctorProfile doctor =doctorProfileRepository.findByAccountId(account.getId())
        .orElseThrow(()-> new ResourceNotFoundException("doctor not found"));
        if (availabilitySlotRepository.existsOverlapping(doctor.getId(), start, end)) {
            throw new IllegalArgumentException("Overlapping slot already exists.");
        }

        var withdrawn = availabilitySlotRepository.findFirstByDoctorIdAndStartTimeAndEndTimeAndWithdrawnTrueOrderByIdAsc(doctor.getId(),start,end);
        if (withdrawn.isPresent()) {
            withdrawn.get().setWithdrawn(false);
            notifications.enqueue(account, Event.AVAILABILITY_CHANGED);
            return;
        }

        AvailabilitySlot slot = AvailabilitySlot.builder()
                .doctor(doctor)
                .startTime(start)
                .endTime(end)
                .booked(false)
                .build();

        availabilitySlotRepository.save(slot);
        notifications.enqueue(account, Event.AVAILABILITY_CHANGED);
    }

    public List<AvailabilitySlot> getAvailableSlots(Long doctorId,int page,int size) {
        return availabilitySlotRepository.findOpen(doctorId, LocalDateTime.now(), page(page,size)).getContent();
    }

    public List<AvailabilitySlot> getDoctorSlots(String email,int page,int size) {
        Account account = accountRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor account not found."));

        DoctorProfile doctor = doctorProfileRepository.findByAccountId(account.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found."));

        return availabilitySlotRepository.findByDoctorId(doctor.getId(), page(page,size)).getContent();
    }
    @Transactional
    public void removeSlot(String email, Long id) {
        var slot = availabilitySlotRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Slot not found."));
        var account = slot.getDoctor().getAccount();
        if (!account.getEmail().equals(email)) throw new org.springframework.security.access.AccessDeniedException("Not your slot.");
        if (slot.isBooked()) throw new IllegalArgumentException("Cancel the appointment before removing its slot.");
        if (!slot.getStartTime().isAfter(LocalDateTime.now())) throw new IllegalArgumentException("Past slots are retained as history.");
        slot.setWithdrawn(true);
        notifications.enqueue(account, Event.AVAILABILITY_CHANGED);
    }

    private static org.springframework.data.domain.PageRequest page(int page,int size) {
        return com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.by("startTime","id"));
    }
}
