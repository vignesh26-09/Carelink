package com.learning.carelink.storage.application;

import com.learning.carelink.storage.domain.DoctorCertificate;
import com.learning.carelink.storage.domain.DoctorCertificateRepository;
import java.util.*;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CertificateService {
    private final DoctorCertificateRepository repository;

    public Optional<DoctorCertificate> findById(Long accountId) { return repository.findById(accountId); }
    public boolean existsById(Long accountId) { return repository.existsById(accountId); }
    public Set<Long> uploadedFor(Collection<Long> ids) { return repository.uploadedFor(ids); }
    public DoctorCertificate save(DoctorCertificate certificate) { return repository.save(certificate); }
}
