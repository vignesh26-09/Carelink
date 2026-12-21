package com.learning.carelink.doctor.api;

import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.doctor.application.DoctorProfessionalService;
import com.learning.carelink.doctor.application.DoctorProfessionalService.ProfessionalProfile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/doctor/profile")
@PreAuthorize("hasAnyRole('DOCTOR','PENDING_DOCTOR')")
@RequiredArgsConstructor
public class DoctorProfessionalController {
    private final DoctorProfessionalService service;
    @io.swagger.v3.oas.annotations.media.Schema(name="DoctorProfileRequest")
    public record ProfileRequest(@NotBlank @Size(max=100) String name,@NotBlank @Size(max=120) String specialty,
        @Size(max=100) String registrationNumber,@Size(max=1000) String qualifications,
        @NotNull @Size(max=20) List<@NotBlank @Size(max=40) @Pattern(regexp="[^,]+") String> languages,
        @Size(max=3000) String bio,@Size(max=500) String photo,@NotNull @PositiveOrZero Integer experience,
        @NotNull @Positive @DecimalMax("100000.00") @Digits(integer=6,fraction=2) BigDecimal fee,@Size(max=32) String phone) {}
    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary="Profile")
    public ProfessionalProfile profile(@AuthenticationPrincipal AccountUserDetails user) {
        return service.profile(user.getAccount().getId());
    }
    @PutMapping
    @io.swagger.v3.oas.annotations.Operation(summary="Update")
    public ProfessionalProfile update(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody ProfileRequest request) {
        return service.update(user,request.name(),request.specialty(),request.registrationNumber(),request.qualifications(),
            request.languages(),request.bio(),request.photo(),request.experience(),request.fee(),request.phone());
    }
}
