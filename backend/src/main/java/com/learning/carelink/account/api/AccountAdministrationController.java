package com.learning.carelink.account.api;

import com.learning.carelink.common.api.ApiViews;

import com.learning.carelink.common.api.ApiViews.AccountSummary;
import com.learning.carelink.common.api.ApiViews.DoctorSummary;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.account.application.AccountAdministrationService;
import com.learning.carelink.account.application.AccountAdministrationService.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AccountAdministrationController {
    private final AccountAdministrationService admin;

    @GetMapping("/doctors") @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Doctors")
    public List<DoctorSummary> doctors(@AuthenticationPrincipal AccountUserDetails user,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) {
        return admin.doctors(user,page,size);
    }
    @GetMapping("/doctor-applications") @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Applications")
    public List<Application> applications(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) {
        return admin.applications(user,page,size);
    }
    @GetMapping("/doctor-applications/count") @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Pending count")
    public Map<String,Long> pendingCount(@AuthenticationPrincipal AccountUserDetails user) {
        return admin.pendingCount(user);
    }
    @PostMapping("/doctor-applications/{profileId}/approve") @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Approve doctor")
    public void approveDoctor(@AuthenticationPrincipal AccountUserDetails user,@PathVariable Long profileId) {
        admin.approveDoctor(user,profileId);
    }
    @GetMapping("/doctor-applications/{profileId}/certificate") @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Application certificate")
    public ResponseEntity<byte[]> applicationCertificate(@AuthenticationPrincipal AccountUserDetails user,@PathVariable Long profileId) {
        return admin.applicationCertificate(user,profileId);
    }
    @GetMapping("/accounts") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Administrators")
    public List<AccountSummary> administrators(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) { return admin.administrators(page,size); }
    @PostMapping("/accounts") @PreAuthorize("hasRole('MASTER_ADMIN')") @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Create administrator")
    public AccountSummary createAdministrator(@Valid @RequestBody NewAdministrator request) { return admin.createAdministrator(request); }
    @PatchMapping("/accounts/{id}") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Set administrator active")
    public AccountSummary setAdministratorActive(@PathVariable Long id,@Valid @RequestBody ActiveStatus status) {
        return admin.setAdministratorActive(id,status);
    }
    @PatchMapping("/accounts/{id}/hospital") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Assign hospital")
    public AccountSummary assignHospital(@PathVariable Long id,@Valid @RequestBody HospitalAssignment request) {
        return admin.assignHospital(id,request);
    }
}
