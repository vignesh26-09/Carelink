package com.learning.carelink.account.application;

import com.learning.carelink.common.api.ApiViews;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.doctor.application.DoctorService;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.common.api.ApiViewMapper;
import com.learning.carelink.common.api.ApiViews.AccountSummary;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.notification.domain.NotificationTemplate;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.doctor.application.DoctorProfileService;
import com.learning.carelink.storage.application.CertificateService;
import com.learning.carelink.hospital.application.HospitalCatalogService;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.notification.application.EmailNotifications;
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

@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class AccountAdministrationService {
    private final AccountRepository accounts;
    private final DoctorProfileService doctors;
    private final HospitalCatalogService hospitals;
    private final CertificateService certificates;
    private final PasswordEncoder passwords;
    private final EmailNotifications notifications;
    private final ApiViewMapper mapper;
    private final com.learning.carelink.doctor.application.DoctorService doctorService;

    public List<com.learning.carelink.common.api.ApiViews.DoctorSummary> doctors(AccountUserDetails user,
            int page, int size) {
        return doctorService.administratorsDirectory(user.getAccount(),
            com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.by("id")))
            .map(mapper::doctor).getContent();
    }

    public List<Application> applications(AccountUserDetails user,int page,int size) {
        Account reviewer = user.getAccount();
        if (reviewer.isMasterAdmin()) return List.of();
        var pending = doctors.findByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountHospitalIdOrderByFullNameAsc(reviewer.getHospitalId(),com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.unsorted())).getContent();
        if (pending.isEmpty()) return List.of();
        var uploaded = certificates.uploadedFor(pending.stream().map(doctor -> doctor.getAccount().getId()).toList());
        return pending.stream().map(doctor -> new Application(doctor.getId(), doctor.getFullName(), mapper.account(doctor.getAccount()),
                doctor.getSpecialization(), doctor.getYearsOfExperience(), doctor.getConsultationFee(),
                doctor.getRegistrationNumber(), uploaded.contains(doctor.getAccount().getId()),
                doctors.membershipId(doctor.getId(),reviewer.getHospitalId()).orElse(null))).toList();
    }

    @io.swagger.v3.oas.annotations.media.Schema(name="LegacyDoctorApplication")
    public record Application(Long id, String fullName, AccountSummary account, String specialization,
            Integer yearsOfExperience, java.math.BigDecimal consultationFee, String registrationNumber,
            boolean certificateUploaded, java.util.UUID membershipId) {}

    public Map<String, Long> pendingCount(AccountUserDetails user) {
        Account reviewer = user.getAccount();
        long count = reviewer.isMasterAdmin()
                ? doctors.countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrue()
                : doctors.countByAccountDoctorApprovedFalseAndAccountActiveTrueAndAccountVerifiedTrueAndAccountHospitalId(reviewer.getHospitalId());
        return Map.of("pendingApprovals", count);
    }

    @Transactional
    public void approveDoctor(AccountUserDetails user, Long profileId) {
        Long accountId = doctors.findAccountId(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor application not found."));
        Account doctor = lock(accountId);
        requireApprovalScope(lock(user.getAccount().getId()), doctor);
        if (!doctor.isActive() || !doctor.isVerified() || doctor.getRole() != Role.DOCTOR) {
            throw new IllegalArgumentException("The doctor must have an active account and verify their email first.");
        }
        var membershipStatus=doctors.membershipStatus(profileId,doctor.getHospitalId()).orElse("PENDING");
        if (membershipStatus.equals("REJECTED") || membershipStatus.equals("SUSPENDED"))
            throw new IllegalArgumentException("This membership requires a new review or reinstatement.");
        if (doctor.getHospitalId()!=null && !certificates.existsById(accountId))
            throw new IllegalArgumentException("Review the uploaded certificate before approving.");
        if (!doctor.isDoctorApproved() || (doctor.getHospitalId()!=null && membershipStatus.equals("PENDING"))) {
            if(doctor.getHospitalId()!=null) doctors.approvePrimaryMembership(profileId,doctor.getHospitalId(),user.getAccount().getId());
            doctor.approveDoctor();
            DoctorProfile profile = doctors.findById(profileId).orElseThrow();
            profile.setApprovedByAccountId(user.getAccount().getId());
            profile.setApprovedAt(Instant.now());
            notifications.enqueue(doctor, NotificationTemplate.DOCTOR_APPROVED);
        }
    }

    static void requireApprovalScope(Account reviewer, Account doctor) {
        if (!reviewer.isActive() || reviewer.isMasterAdmin() || !Objects.equals(reviewer.getHospitalId(), doctor.getHospitalId())) {
            throw new AccessDeniedException("This doctor application belongs to a different approval queue.");
        }
    }

    public ResponseEntity<byte[]> applicationCertificate(AccountUserDetails user, Long profileId) {
        var doctor = doctors.findById(profileId)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor application not found.")).getAccount();
        requireApprovalScope(user.getAccount(), doctor);
        if (!doctor.isActive() || !doctor.isVerified() || doctor.isDoctorApproved()) {
            throw new ResourceNotFoundException("Doctor application not found.");
        }
        return ProfileManagementService.download(certificates, doctor.getId());
    }

    public List<AccountSummary> administrators(int page,int size) {
        return accounts.findByRoleAndMasterAdminFalseOrderByEmailAsc(Role.CLINIC_ADMIN,page(page,size)).map(mapper::account).getContent();
    }

    public record NewAdministrator(@NotBlank @Email @Size(max = 254) String email,
                                   @NotBlank @Size(min = 12, max = 72) String password,
                                   @Size(max = 255) String hospitalId) {}
    public record ActiveStatus(@NotNull Boolean active) {}
    public record HospitalAssignment(@NotBlank @Size(max = 255) String hospitalId) {}

    @Transactional
    public AccountSummary createAdministrator(NewAdministrator request) {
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
        notifications.enqueue(admin, NotificationTemplate.ACCOUNT_CREATED);
        return mapper.account(admin);
    }

    @Transactional
    public AccountSummary setAdministratorActive(Long id, ActiveStatus status) {
        Account admin = lockAdministrator(id);
        if (admin.isActive() != status.active()) {
            admin.setActive(status.active());
            admin.invalidateSessions();
            notifications.enqueue(admin, status.active() ? NotificationTemplate.ACCOUNT_ENABLED : NotificationTemplate.ACCOUNT_DISABLED);
        }
        return mapper.account(admin);
    }

    @Transactional
    public AccountSummary assignHospital(Long id, HospitalAssignment request) {
        requireHospital(request.hospitalId());
        Account admin = lockAdministrator(id);
        if (!request.hospitalId().equals(admin.getHospitalId())) admin.assignHospital(request.hospitalId());
        return mapper.account(admin);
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

    private static org.springframework.data.domain.Pageable page(int page,int size) {
        return com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.by("id"));
    }

    private Account lock(Long id) {
        return accounts.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Account not found."));
    }
}
