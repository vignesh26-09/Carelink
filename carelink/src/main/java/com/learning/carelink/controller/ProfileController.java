package com.learning.carelink.controller;

import com.learning.carelink.entity.DoctorCertificate;
import com.learning.carelink.exception.ResourceNotFoundException;
import com.learning.carelink.repository.AccountRepository;
import com.learning.carelink.repository.DoctorCertificateRepository;
import com.learning.carelink.repository.DoctorProfileRepository;
import com.learning.carelink.repository.PatientProfileRepository;
import com.learning.carelink.security.AccountUserDetails;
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

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {
    private static final int MAX_CERTIFICATE_BYTES = 5 * 1024 * 1024;
    private final AccountRepository accounts;
    private final PatientProfileRepository patients;
    private final DoctorProfileRepository doctors;
    private final DoctorCertificateRepository certificates;

    @PutMapping("/patient")
    @PreAuthorize("hasRole('PATIENT')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void updatePatient(@AuthenticationPrincipal AccountUserDetails user, @Valid @RequestBody PatientDetails details) {
        updateAccountDetails(user, null, details.contactNumber(), null);
        var profile = patients.findByAccountId(user.getAccount().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient profile not found."));
        profile.setFullName(details.fullName().strip());
        profile.setBloodGroup(details.bloodGroup());
        profile.setEmergencyContact(details.emergencyContact().strip());
    }

    @PutMapping("/doctor")
    @PreAuthorize("hasAnyRole('DOCTOR', 'PENDING_DOCTOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void updateDoctor(@AuthenticationPrincipal AccountUserDetails user, @Valid @RequestBody DoctorDetails details) {
        updateAccountDetails(user, null, details.contactNumber(), details.qualification());
        var profile = doctors.findByAccountId(user.getAccount().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found."));
        profile.setFullName(details.fullName().strip());
        profile.setSpecialization(details.specialization().strip());
        profile.setYearsOfExperience(details.yearsOfExperience());
        profile.setConsultationFee(details.consultationFee());
        profile.setRegistrationNumber(details.registrationNumber() == null ? null : details.registrationNumber().strip());
    }

    @PutMapping("/administrator")
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN', 'HOSPITAL_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void updateAdministrator(@AuthenticationPrincipal AccountUserDetails user, @Valid @RequestBody AdministratorDetails details) {
        updateAccountDetails(user, details.fullName(), details.contactNumber(), details.qualification());
    }

    private void updateAccountDetails(AccountUserDetails user, String name, String contactNumber, String qualification) {
        var account = accounts.findByIdForUpdate(user.getAccount().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found."));
        account.updateProfileInformation(name, contactNumber, qualification);
    }

    @PutMapping(value = "/doctor/certificate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('DOCTOR', 'PENDING_DOCTOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void uploadCertificate(@AuthenticationPrincipal AccountUserDetails user,
                                  @RequestParam("file") MultipartFile file) throws IOException {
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

    @GetMapping("/doctor/certificate")
    @PreAuthorize("hasAnyRole('DOCTOR', 'PENDING_DOCTOR')")
    public ResponseEntity<byte[]> ownCertificate(@AuthenticationPrincipal AccountUserDetails user) {
        return download(certificates, user.getAccount().getId());
    }

    static ResponseEntity<byte[]> download(DoctorCertificateRepository certificates, Long accountId) {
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
