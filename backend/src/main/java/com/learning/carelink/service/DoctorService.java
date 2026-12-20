package com.learning.carelink.service;
import java.util.List;

import org.springframework.stereotype.Service;
import com.learning.carelink.exception.ResourceNotFoundException;
import com.learning.carelink.entity.DoctorProfile;
import com.learning.carelink.repository.DoctorProfileRepository;
import com.learning.carelink.repository.AccountRepository;
import com.learning.carelink.service.EmailNotifications;
import com.learning.carelink.entity.PendingEmail.Event;
import lombok.*;
@Service
@RequiredArgsConstructor
public class DoctorService {
    private final DoctorProfileRepository doctorProfileRepository;
    private final AccountRepository accounts;
    private final EmailNotifications notifications;

    public List<DoctorProfile> getAllDoctors(){
        return doctorProfileRepository.findAll().stream().filter(d -> d.getAccount().canPractice()).toList();
    }

    @org.springframework.transaction.annotation.Transactional
    public void deleteDoctor(Long id){
        Long accountId = doctorProfileRepository.findAccountId(id)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found."));
        var account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found."));
        if (account.isActive()) {
            account.setActive(false);
            account.invalidateSessions();
            notifications.enqueue(account, Event.ACCOUNT_DISABLED);
        }
    }
}
