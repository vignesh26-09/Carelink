package com.learning.carelink.billing.api;

import com.learning.carelink.common.api.ApiViews;

import com.learning.carelink.common.api.ApiViewMapper;
import com.learning.carelink.common.api.ApiViews.InvoiceSummary;
import com.learning.carelink.consultation.api.CarePlanDto;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.billing.application.CarePlanService;
import com.learning.carelink.scheduling.application.ScheduleService;
import com.learning.carelink.hospital.application.DashboardService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CareWorkflowController {
    private final CarePlanService plans;
    private final ScheduleService schedule;
    private final DashboardService reporting;
    private final ApiViewMapper mapper;

    @PostMapping("/consultations/{id}/care-plan")
    @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Complete")
    public InvoiceSummary complete(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long id, @Valid @RequestBody CarePlanDto dto) {
        return mapper.invoice(plans.complete(user.getUsername(),id,dto));
    }
    @PostMapping("/appointments/{id}/accept")
    @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Accept")
    public InvoiceSummary accept(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long id) {
        return mapper.invoice(plans.accept(user.getUsername(),id));
    }
    @PostMapping("/appointments/{id}/demo-pay")
    @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Pay")
    public InvoiceSummary pay(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long id) {
        return mapper.invoice(plans.demoPay(user.getUsername(),id));
    }
    @DeleteMapping("/schedule/slots/{id}")
    @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Remove slot")
    public void removeSlot(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long id) {
        schedule.removeSlot(user.getUsername(),id);
    }
    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Dashboard")
    public DashboardService.Dashboard dashboard(@AuthenticationPrincipal AccountUserDetails user) {
        return reporting.dashboard(user.getAccount());
    }
    @GetMapping("/public/impact")
    @io.swagger.v3.oas.annotations.Operation(summary="Public impact")
    public Map<String,Long> publicImpact() {
        return reporting.publicImpact();
    }
}
