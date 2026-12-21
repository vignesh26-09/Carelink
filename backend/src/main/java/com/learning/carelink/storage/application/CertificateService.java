package com.learning.carelink.storage.application;

import com.learning.carelink.storage.domain.DoctorCertificate;
import com.learning.carelink.storage.domain.DoctorCertificateRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @RequiredArgsConstructor
public class CertificateService {
    private final DoctorCertificateRepository repository;
    private final StorageService storage;
    private final JdbcTemplate jdbc;

    public Optional<DoctorCertificate> findById(Long accountId) {
        return repository.findById(accountId).map(certificate->{
            var keys=jdbc.query("SELECT storage_key FROM documents WHERE legacy_certificate_account_id=?",(rs,n)->rs.getString(1),accountId);
            if(keys.isEmpty() || keys.getFirst().startsWith("legacy-certificates/")) return certificate;
            try(var stream=storage.open(keys.getFirst())) {return new DoctorCertificate(accountId,certificate.getMediaType(),stream.readAllBytes());}
            catch(java.io.IOException ex){throw new IllegalStateException("Certificate unavailable.");}
        });
    }
    public boolean existsById(Long accountId) {return repository.existsById(accountId);}
    public Set<Long> uploadedFor(Collection<Long> ids) {return repository.uploadedFor(ids);}
    @Transactional
    public DoctorCertificate save(DoctorCertificate certificate) {
        byte[] content=certificate.getContent();
        String key=storage.put(content,certificate.getMediaType());
        repository.saveAndFlush(new DoctorCertificate(certificate.getAccountId(),certificate.getMediaType(),new byte[0]));
        String checksum;
        try {checksum=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(content));}
        catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("Checksum unavailable.");}
        jdbc.update("""
            INSERT INTO documents(owner_id,hospital_id,kind,storage_key,size_bytes,content_type,checksum,legacy_certificate_account_id)
            SELECT id,hospital_id,'CERTIFICATE',?,?,?,?,id FROM accounts WHERE id=?
            ON CONFLICT(legacy_certificate_account_id) DO UPDATE SET storage_key=excluded.storage_key,size_bytes=excluded.size_bytes,
              content_type=excluded.content_type,checksum=excluded.checksum,hospital_id=excluded.hospital_id
            """,key,content.length,certificate.getMediaType(),checksum,certificate.getAccountId());
        return certificate;
    }
}
