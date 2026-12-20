package com.learning.carelink.account.application;

import com.learning.carelink.account.domain.Account;

import com.learning.carelink.storage.domain.DoctorCertificate;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.storage.application.CertificateService;
import com.learning.carelink.doctor.application.DoctorProfileService;
import com.learning.carelink.patient.application.PatientProfileService;
import com.learning.carelink.common.security.AccountUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class ProfileManagementService {
    private static final int MAX_CERTIFICATE_BYTES = 5 * 1024 * 1024;
    private final AccountRepository accounts;
    private final PatientProfileService patients;
    private final DoctorProfileService doctors;
    private final CertificateService certificates;

    @Transactional
    public void updatePatient(AccountUserDetails user, PatientDetails details) {
        updateAccountDetails(user, null, details.contactNumber(), null);
        var profile = patients.findByAccountId(user.getAccount().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient profile not found."));
        profile.setFullName(details.fullName().strip());
        profile.setBloodGroup(details.bloodGroup());
        profile.setEmergencyContact(details.emergencyContact().strip());
    }

    @Transactional
    public void updateDoctor(AccountUserDetails user, DoctorDetails details) {
        updateAccountDetails(user, null, details.contactNumber(), details.qualification());
        var profile = doctors.findByAccountId(user.getAccount().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found."));
        profile.setFullName(details.fullName().strip());
        profile.setSpecialization(details.specialization().strip());
        profile.setYearsOfExperience(details.yearsOfExperience());
        profile.setConsultationFee(details.consultationFee());
        profile.setRegistrationNumber(details.registrationNumber() == null ? null : details.registrationNumber().strip());
    }

    @Transactional
    public void updateAdministrator(AccountUserDetails user, AdministratorDetails details) {
        updateAccountDetails(user, details.fullName(), details.contactNumber(), details.qualification());
    }

    private void updateAccountDetails(AccountUserDetails user, String name, String contactNumber, String qualification) {
        var account = accounts.findByIdForUpdate(user.getAccount().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found."));
        account.updateProfileInformation(name, contactNumber, qualification);
    }

    @Transactional
    public void uploadCertificate(AccountUserDetails user,
                                  MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_CERTIFICATE_BYTES) {
            throw new IllegalArgumentException("Choose a PDF, JPEG, or PNG file up to 5 MB.");
        }
        byte[] bytes = file.getBytes();
        String type;
        if (startsWith(bytes, 0x25, 0x50, 0x44, 0x46, 0x2d)) type = "application/pdf";
        else if (startsWith(bytes, 0xff, 0xd8, 0xff)) type = "image/jpeg";
        else if (startsWith(bytes, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) type = "image/png";
        else throw new IllegalArgumentException("Choose a PDF, JPEG, or PNG certificate.");
        Long id = user.getAccount().getId();
        accounts.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Doctor account not found."));
        certificates.save(new DoctorCertificate(id, type, bytes));
    }

    public ResponseEntity<byte[]> ownCertificate(AccountUserDetails user) {
        return download(certificates, user.getAccount().getId());
    }

    public static ResponseEntity<byte[]> download(CertificateService certificates, Long accountId) {
        var certificate = certificates.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("A certificate has not been uploaded."));
        String extension = switch (certificate.getMediaType()) {
            case "application/pdf" -> "pdf";
            case "image/jpeg" -> "jpg";
            default -> "png";
        };
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(certificate.getMediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("doctor-certificate." + extension).build().toString())
                .body(certificate.getContent());
    }

    private static boolean startsWith(byte[] content, int... signature) {
        if (content.length < signature.length) return false;
        for (int index = 0; index < signature.length; index++) {
            if (Byte.toUnsignedInt(content[index]) != signature[index]) return false;
        }
        return true;
    }

    public record PatientDetails(@NotBlank @Size(max = 100) String fullName,
            @NotBlank @Pattern(regexp = "(?:A|B|AB|O)[+-]|Unknown") String bloodGroup,
            @NotBlank @Size(max = 32) String emergencyContact,
            @Size(max = 32) String contactNumber) {}

    public record DoctorDetails(@NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(max = 120) String specialization,
            @NotNull @PositiveOrZero Integer yearsOfExperience,
            @NotNull @Positive @DecimalMax("100000.00") @Digits(integer = 6, fraction = 2) BigDecimal consultationFee,
            @Size(max = 100) String registrationNumber,
            @Size(max = 32) String contactNumber,
            @Size(max = 160) String qualification) {}

    public record AdministratorDetails(@NotBlank @Size(max = 100) String fullName,
            @Size(max = 32) String contactNumber,
            @Size(max = 160) String qualification) {}
}
