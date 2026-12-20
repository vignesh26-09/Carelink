package com.learning.carelink.doctor.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.doctor.application.DoctorPatientService;
import com.learning.carelink.doctor.application.DoctorPatientService.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/doctor")
@PreAuthorize("hasRole('DOCTOR')")
@RequiredArgsConstructor
public class DoctorPatientController {
    private final DoctorPatientService service;
    @GetMapping("/patients")
    @io.swagger.v3.oas.annotations.Operation(summary="Patients")
    public PageResponse<Patient> patients(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) { return service.patients(user.getAccount().getId(),page,size); }
    @GetMapping("/patients/{id}/history")
    @io.swagger.v3.oas.annotations.Operation(summary="History")
    public PageResponse<Visit> history(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return service.history(user.getAccount().getId(),id,page,size);
    }
    @GetMapping("/today-queue")
    @io.swagger.v3.oas.annotations.Operation(summary="Today")
    public PageResponse<QueueItem> today(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="20") int size) { return service.today(user.getAccount().getId(),page,size); }
}
