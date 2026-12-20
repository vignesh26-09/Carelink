package com.learning.carelink.doctor.application;

import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.doctor.domain.DoctorProfileRepository;
import java.util.*;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DoctorProfileService {
    private final DoctorProfileRepository repository;

    public void approvePrimaryMembership(Long profileId,String hospitalId,Long reviewer) { repository.approvePrimaryMembership(profileId,hospitalId,reviewer); }
    public Optional<UUID> membershipId(Long profileId,String hospitalId) { return repository.membershipId(profileId,hospitalId); }
    public boolean canPracticeAt(Long profileId,String hospitalId) { return hospitalId==null||repository.canPracticeAt(profileId,hospitalId); }
    public Optional<String> membershipStatus(Long profileId,String hospitalId) { return repository.membershipStatus(profileId,hospitalId); }
    public Optional<DoctorProfile> findByAccountId(Long id) { return repository.findByAccountId(id); }
    public Optional<DoctorProfile> findByPublicId(UUID id) { return repository.findByPublicId(id); }
    public Optional<DoctorProfile> findById(Long id) { return repository.findById(id); }
    public Optional<Long> findAccountId(Long id) { return repository.findAccountId(id); }
    public DoctorProfile save(DoctorProfile profile) { return repository.save(profile); }
    public Page<DoctorProfile> findByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountHospitalIdOrderByFullNameAsc(String hospitalId,Pageable page) {
        return repository.findByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountHospitalIdOrderByFullNameAsc(hospitalId,page);
    }
    public long countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrue() {
        return repository.countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrue();
    }
    public long countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrueAndAccountHospitalId(String hospitalId) {
        return repository.countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrueAndAccountHospitalId(hospitalId);
    }
}
