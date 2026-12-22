package com.learning.carelink.doctor.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.doctor.application.DoctorApprovalService;
import com.learning.carelink.doctor.application.DoctorApprovalService.Application;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('HOSPITAL_ADMIN')")
@RequiredArgsConstructor
public class DoctorApprovalController {
    private final DoctorApprovalService approvals;
    public record Decision(@NotBlank @Size(max=1000) String reason) {}
    @GetMapping("/doctors")
    @io.swagger.v3.oas.annotations.Operation(summary="Hospital doctor memberships")
    public PageResponse<Application> doctors(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) { return approvals.memberships(user.getAccount(),page,size,false); }
    @GetMapping("/doctor-applications")
    @io.swagger.v3.oas.annotations.Operation(summary="Applications")
    public PageResponse<Application> applications(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) { return approvals.applications(user.getAccount(),page,size); }
    @GetMapping("/doctor-applications/{id}/certificate")
    @io.swagger.v3.oas.annotations.Operation(summary="Certificate")
    public ResponseEntity<byte[]> certificate(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return approvals.certificate(user,id);
    }
    @PostMapping("/doctor-applications/{id}/approve") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Approve")
    public void approve(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) { approvals.approve(user,id); }
    @PostMapping("/doctor-applications/{id}/reject") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Reject")
    public void reject(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody Decision decision) {
        approvals.reject(user.getAccount(),id,decision.reason());
    }
    @PostMapping("/doctors/{id}/suspend") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Suspend")
    public void suspend(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody Decision decision) {
        approvals.suspend(user.getAccount(),id,decision.reason());
    }
    @PostMapping("/doctors/{id}/reinstate") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Reinstate")
    public void reinstate(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) { approvals.reinstate(user.getAccount(),id); }
}
