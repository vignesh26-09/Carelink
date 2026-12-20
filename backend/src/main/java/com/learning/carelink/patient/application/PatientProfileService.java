package com.learning.carelink.patient.application;

import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.patient.domain.PatientProfileRepository;
import java.util.*;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PatientProfileService {
    private final PatientProfileRepository repository;

    public Optional<PatientProfile> findByAccountId(Long id) { return repository.findByAccountId(id); }
    public PatientProfile save(PatientProfile profile) { return repository.save(profile); }
}
