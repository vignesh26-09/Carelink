package com.learning.carelink.controller;

import com.learning.carelink.entity.Account;
import com.learning.carelink.entity.DoctorProfile;
import com.learning.carelink.entity.PendingEmail.Event;
import com.learning.carelink.enums.Role;
import com.learning.carelink.exception.ResourceNotFoundException;
import com.learning.carelink.repository.AccountRepository;
import com.learning.carelink.repository.DoctorProfileRepository;
import com.learning.carelink.repository.DoctorCertificateRepository;
import com.learning.carelink.repository.HospitalRepository;
import com.learning.carelink.security.AccountUserDetails;
import com.learning.carelink.service.EmailNotifications;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AccountAdministrationController {
    private final AccountRepository accounts;
    private final DoctorProfileRepository doctors;
    private final HospitalRepository hospitals;
    private final DoctorCertificateRepository certificates;
    private final PasswordEncoder passwords;
    private final EmailNotifications notifications;

    @GetMapping("/doctor-applications")
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN', 'HOSPITAL_ADMIN')")
    public List<Application> applications(@AuthenticationPrincipal AccountUserDetails user) {
        Account reviewer = user.getAccount();
        if (reviewer.isMasterAdmin()) return List.of();
        var pending = doctors.findByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountHospitalIdOrderByFullNameAsc(reviewer.getHospitalId());
        if (pending.isEmpty()) return List.of();
        var uploaded = certificates.uploadedFor(pending.stream().map(doctor -> doctor.getAccount().getId()).toList());
        return pending.stream().map(doctor -> new Application(doctor.getId(), doctor.getFullName(), doctor.getAccount(),
                doctor.getSpecialization(), doctor.getYearsOfExperience(), doctor.getConsultationFee(),
                doctor.getRegistrationNumber(), uploaded.contains(doctor.getAccount().getId()))).toList();
    }

    public record Application(Long id, String fullName, Account account, String specialization,
            Integer yearsOfExperience, java.math.BigDecimal consultationFee, String registrationNumber,
            boolean certificateUploaded) {}

    @GetMapping("/doctor-applications/count")
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN', 'HOSPITAL_ADMIN')")
    public Map<String, Long> pendingCount(@AuthenticationPrincipal AccountUserDetails user) {
        Account reviewer = user.getAccount();
        long count = reviewer.isMasterAdmin()
                ? doctors.countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrue()
                : doctors.countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrueAndAccountHospitalId(reviewer.getHospitalId());
        return Map.of("pendingApprovals", count);
    }

    @PostMapping("/doctor-applications/{profileId}/approve")
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN', 'HOSPITAL_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void approveDoctor(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long profileId) {
        Long accountId = doctors.findAccountId(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor application not found."));
        Account doctor = lock(accountId);
        requireApprovalScope(lock(user.getAccount().getId()), doctor);
        if (!doctor.isActive() || !doctor.isVerified() || doctor.getRole() != Role.DOCTOR) {
            throw new IllegalArgumentException("The doctor must have an active account and verify their email first.");
        }
        if (!doctor.isDoctorApproved()) {
            doctor.approveDoctor();
            DoctorProfile profile = doctors.findById(profileId).orElseThrow();
            profile.setApprovedByAccountId(user.getAccount().getId());
            profile.setApprovedAt(Instant.now());
            notifications.enqueue(doctor, Event.DOCTOR_APPROVED);
        }
    }

    static void requireApprovalScope(Account reviewer, Account doctor) {
        if (!reviewer.isActive() || reviewer.isMasterAdmin() || !Objects.equals(reviewer.getHospitalId(), doctor.getHospitalId())) {
            throw new AccessDeniedException("This doctor application belongs to a different approval queue.");
        }
    }

    @GetMapping("/doctor-applications/{profileId}/certificate")
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN', 'HOSPITAL_ADMIN')")
    public ResponseEntity<byte[]> applicationCertificate(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long profileId) {
        var doctor = doctors.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor application not found.")).getAccount();
        requireApprovalScope(user.getAccount(), doctor);
        if (!doctor.isActive() || !doctor.isVerified() || doctor.isDoctorApproved()) {
            throw new ResourceNotFoundException("Doctor application not found.");
        }
        return ProfileController.download(certificates, doctor.getId());
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasRole('MASTER_ADMIN')")
    public List<Account> administrators() {
        return accounts.findByRoleAndMasterAdminFalseOrderByEmailAsc(Role.CLINIC_ADMIN);
    }

    public record NewAdministrator(@NotBlank @Email @Size(max = 254) String email,
                                   @NotBlank @Size(min = 12, max = 72) String password,
                                   @Size(max = 255) String hospitalId) {}
    public record ActiveStatus(@NotNull Boolean active) {}
    public record HospitalAssignment(@NotBlank @Size(max = 255) String hospitalId) {}

    @PostMapping("/accounts")
    @PreAuthorize("hasRole('MASTER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Account createAdministrator(@Valid @RequestBody NewAdministrator request) {
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("The password must fit within 72 UTF-8 bytes.");
        }
        if (accounts.existsByEmail(email)) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }

        String hospitalId = request.hospitalId();
        if (hospitalId != null) requireHospital(hospitalId);
        Account admin = accounts.save(Account.builder().email(email).password(passwords.encode(request.password()))
                .role(Role.CLINIC_ADMIN).verified(true).hospitalId(hospitalId).build());
        notifications.enqueue(admin, Event.ACCOUNT_CREATED);
        return admin;
    }

    @PatchMapping("/accounts/{id}")
    @PreAuthorize("hasRole('MASTER_ADMIN')")
    @Transactional
    public Account setAdministratorActive(@PathVariable Long id, @Valid @RequestBody ActiveStatus status) {
        Account admin = lockAdministrator(id);
        if (admin.isActive() != status.active()) {
            admin.setActive(status.active());
            admin.invalidateSessions();
            notifications.enqueue(admin, status.active() ? Event.ACCOUNT_ENABLED : Event.ACCOUNT_DISABLED);
        }
        return admin;
    }

    @PatchMapping("/accounts/{id}/hospital")
    @PreAuthorize("hasRole('MASTER_ADMIN')")
    @Transactional
    public Account assignHospital(@PathVariable Long id, @Valid @RequestBody HospitalAssignment request) {
        requireHospital(request.hospitalId());
        Account admin = lockAdministrator(id);
        if (!request.hospitalId().equals(admin.getHospitalId())) admin.assignHospital(request.hospitalId());
        return admin;
    }

    private void requireHospital(String hospitalId) {
        if (!hospitals.existsById(hospitalId)) throw new IllegalArgumentException("Choose a hospital from the CareLink directory.");
    }

    private Account lockAdministrator(Long id) {
        Account admin = lock(id);
        if (admin.getRole() != Role.CLINIC_ADMIN || admin.isMasterAdmin()) {
            throw new ResourceNotFoundException("Administrator account not found.");
        }
        return admin;
    }

    private Account lock(Long id) {
        return accounts.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Account not found."));
    }
}
