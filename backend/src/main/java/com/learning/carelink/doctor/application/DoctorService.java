package com.learning.carelink.doctor.application;

import com.learning.carelink.account.domain.Role;
import com.learning.carelink.doctor.api.RegisterDoctorDto;
import java.util.List;

import org.springframework.stereotype.Service;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.security.ClinicalScope;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.learning.carelink.doctor.domain.DoctorProfileRepository;
import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.NotificationTemplate;
import lombok.*;
@Service
@RequiredArgsConstructor
public class DoctorService {
    private final DoctorProfileRepository doctorProfileRepository;
    private final AccountAccessService accounts;
    private final EmailNotifications notifications;
    private final org.springframework.security.crypto.password.PasswordEncoder passwords;
    private final com.learning.carelink.common.api.ApiViewMapper mapper;

    @org.springframework.cache.annotation.Cacheable(cacheNames="legacyDoctors",condition="!T(org.springframework.transaction.support.TransactionSynchronizationManager).isActualTransactionActive()",sync=true)
    public List<com.learning.carelink.common.api.ApiViews.DoctorDirectoryEntry> directory(int page,int size) {
        var request=com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.by("id"));
        return doctorProfileRepository.findDirectory(request).map(mapper::directory).getContent();
    }

    public Page<DoctorProfile> administratorsDirectory(Account administrator, Pageable pageable) {
        return doctorProfileRepository.findByAccountHospitalId(ClinicalScope.hospital(administrator), pageable);
    }

    @org.springframework.transaction.annotation.Transactional
    public DoctorProfile createDoctor(Account administrator, com.learning.carelink.doctor.api.RegisterDoctorDto dto) {
        String hospitalId = ClinicalScope.hospital(administrator);
        String email = dto.getEmail().strip().toLowerCase(java.util.Locale.ROOT);
        if (accounts.existsByEmail(email)) throw new IllegalArgumentException("An account with this email already exists.");
        if (dto.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("The password must fit within 72 UTF-8 bytes.");
        Account account = accounts.save(Account.builder().email(email).password(passwords.encode(dto.getPassword()))
                .role(com.learning.carelink.account.domain.Role.DOCTOR).verified(true).hospitalId(hospitalId).build());
        DoctorProfile doctor = doctorProfileRepository.save(DoctorProfile.builder().account(account)
                .fullName(dto.getFullName().strip()).specialization(dto.getSpecialization().strip())
                .consultationFee(dto.getConsultationFee()).yearsOfExperience(dto.getYearsOfExperience()).build());
        notifications.enqueue(account, NotificationTemplate.ACCOUNT_CREATED);
        return doctor;
    }

    @org.springframework.transaction.annotation.Transactional
    public void deleteDoctor(Account administrator, Long id){
        Long accountId = doctorProfileRepository.findAccountId(id)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found."));
        var account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found."));
        ClinicalScope.requireDoctor(administrator, account);
        if (account.isActive()) {
            account.setActive(false);
            account.invalidateSessions();
            notifications.enqueue(account, NotificationTemplate.ACCOUNT_DISABLED);
        }
    }
}
