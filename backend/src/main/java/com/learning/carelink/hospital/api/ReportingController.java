package com.learning.carelink.hospital.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.hospital.application.DashboardService;
import com.learning.carelink.hospital.application.ReportingService;
import com.learning.carelink.hospital.application.ReportingService.*;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ReportingController {
    private final ReportingService reports;
    private final DashboardService dashboards;
    @GetMapping("/admin/reports") @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Reports")
    public PageResponse<Daily> reports(@AuthenticationPrincipal AccountUserDetails user,@RequestParam LocalDate from,
        @RequestParam LocalDate to,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return reports.days(user.getAccount(),from,to,page,size);
    }
    @GetMapping("/admin/reports/export") @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Export")
    public ResponseEntity<String> export(@AuthenticationPrincipal AccountUserDetails user,@RequestParam LocalDate from,@RequestParam LocalDate to) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("text/csv"))
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=carelink-report.csv")
            .body(reports.csv(user.getAccount(),from,to));
    }
    @GetMapping("/admin/audit") @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Audit")
    public PageResponse<AuditEntry> audit(@AuthenticationPrincipal AccountUserDetails user,
        @RequestParam(required=false) String action,@RequestParam(required=false) String entityType,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return reports.audit(user.getAccount(),action,entityType,page,size);
    }
    @GetMapping("/platform/audit") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Platform audit")
    public PageResponse<AuditEntry> platformAudit(@AuthenticationPrincipal AccountUserDetails user,
        @RequestParam(required=false) String action,@RequestParam(required=false) String entityType,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return reports.audit(user.getAccount(),action,entityType,page,size);
    }
    @GetMapping("/platform/metrics") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Platform")
    public DashboardService.Dashboard platform(@AuthenticationPrincipal AccountUserDetails user) { return dashboards.dashboard(user.getAccount()); }
    @GetMapping("/doctor/earnings") @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Doctor")
    public DashboardService.Dashboard doctor(@AuthenticationPrincipal AccountUserDetails user) { return dashboards.dashboard(user.getAccount()); }
}
