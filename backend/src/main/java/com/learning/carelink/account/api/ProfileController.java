package com.learning.carelink.account.api;

import com.learning.carelink.account.application.ProfileManagementService;
import com.learning.carelink.account.application.ProfileManagementService.*;
import com.learning.carelink.common.security.AccountUserDetails;
import jakarta.validation.Valid;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {
    private final ProfileManagementService profiles;

    @PutMapping("/patient") @PreAuthorize("hasRole('PATIENT')") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Update patient")
    public void updatePatient(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody PatientDetails details) {
        profiles.updatePatient(user,details);
    }
    @PutMapping("/doctor") @PreAuthorize("hasAnyRole('DOCTOR','PENDING_DOCTOR')") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Update doctor")
    public void updateDoctor(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody DoctorDetails details) {
        profiles.updateDoctor(user,details);
    }
    @PutMapping("/administrator") @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Update administrator")
    public void updateAdministrator(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody AdministratorDetails details) {
        profiles.updateAdministrator(user,details);
    }
    @PutMapping(value="/doctor/certificate",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('DOCTOR','PENDING_DOCTOR')") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Upload certificate")
    public void uploadCertificate(@AuthenticationPrincipal AccountUserDetails user,@RequestParam("file") MultipartFile file) throws IOException {
        profiles.uploadCertificate(user,file);
    }
    @GetMapping("/doctor/certificate") @PreAuthorize("hasAnyRole('DOCTOR','PENDING_DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Own certificate")
    public ResponseEntity<byte[]> ownCertificate(@AuthenticationPrincipal AccountUserDetails user) {
        return profiles.ownCertificate(user);
    }
}
