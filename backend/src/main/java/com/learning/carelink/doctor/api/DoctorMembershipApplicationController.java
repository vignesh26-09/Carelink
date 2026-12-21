package com.learning.carelink.doctor.api;

import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.doctor.application.DoctorApprovalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/doctor/memberships")
@RequiredArgsConstructor
public class DoctorMembershipApplicationController {
    private final DoctorApprovalService approvals;
    @io.swagger.v3.oas.annotations.media.Schema(name="MembershipApplicationRequest")
    public record Application(@NotNull UUID hospitalId,UUID departmentId,
        @NotNull @Positive @DecimalMax("100000.00") @Digits(integer=6,fraction=2) BigDecimal fee,
        @NotEmpty @Size(max=2) List<@NotBlank String> modes) {}
    public record Applied(UUID id,String status) {}

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAnyRole('DOCTOR','PENDING_DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Apply")
    public Applied apply(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody Application request) {
        return new Applied(approvals.apply(user.getAccount().getId(),request.hospitalId(),request.departmentId(),
            request.fee(),request.modes()),"PENDING");
    }
}
