package com.learning.carelink.patient.application;

import com.learning.carelink.notification.domain.PendingEmail;
import com.learning.carelink.patient.domain.PatientProfileRepository;
import java.util.List;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.PendingEmail.Event;
import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.security.ClinicalScope;
import com.learning.carelink.appointment.application.AppointmentAccessService;
import com.learning.carelink.common.error.ResourceNotFoundException;

import org.springframework.stereotype.Service;

import lombok.*;
@Service
@RequiredArgsConstructor
public class PatientService {
    private final PatientProfileRepository patientProfileRepository;
    private final EmailNotifications notifications;
    private final AppointmentAccessService appointments;

    public List<PatientProfile> getAllPatients(Account administrator, int page, int size){
        return patientProfileRepository.findByVisitHospital(ClinicalScope.hospital(administrator),
            com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.by("id"))).getContent();
    }

    @org.springframework.transaction.annotation.Transactional
    public void deletePatient(Account administrator, Long id){
        String hospital = ClinicalScope.hospital(administrator);
        if (hospital != null || !appointments.existsPatientInLegacyQueueOnly(id))
            throw new org.springframework.security.access.AccessDeniedException("Patient accounts are platform-wide.");
        PatientProfile patientProfile= patientProfileRepository.findById(id).orElseThrow(()-> new ResourceNotFoundException("Patient Not found"));
        var account = patientProfile.getAccount();
        if (account.isActive()) {
            account.setActive(false);
            account.invalidateSessions();
            notifications.enqueue(account, Event.ACCOUNT_DISABLED);
        }
    }
}
