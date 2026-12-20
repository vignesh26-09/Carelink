package com.learning.carelink.hospital.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.doctor.api.PublicDoctorSummary;
import com.learning.carelink.hospital.application.PublicDirectoryService;
import com.learning.carelink.hospital.application.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PublicDirectoryController {
    private final PublicDirectoryService directory;
    private final DashboardService reporting;

    @GetMapping("/doctors")
    @Operation(summary="Search the public directory of available doctors")
    public PageResponse<PublicDoctorSummary> doctors(@RequestParam(required=false) String specialty,
            @RequestParam(required=false) String hospital,@RequestParam(required=false) String language,
            @RequestParam(required=false) BigDecimal minFee,@RequestParam(required=false) BigDecimal maxFee,
            @RequestParam(required=false) String mode,@RequestParam(required=false) LocalDate availableBy,
            @RequestParam(defaultValue="name") String sort,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return directory.doctors(specialty,hospital,language,minFee,maxFee,mode,availableBy,sort,page,size);
    }
    @GetMapping("/doctors/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Doctor")
    public PublicDoctorSummary doctor(@PathVariable UUID id,@RequestParam(required=false) UUID membershipId) { return directory.doctor(id,membershipId); }
    @GetMapping("/hospitals")
    @io.swagger.v3.oas.annotations.Operation(summary="Hospitals")
    public PageResponse<PublicDirectoryService.HospitalSummary> hospitals(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) { return directory.hospitals(page,size); }
    @GetMapping("/hospitals/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Hospital")
    public PublicDirectoryService.HospitalDetail hospital(@PathVariable UUID id) { return directory.hospital(id); }
    @GetMapping("/public/impact")
    @io.swagger.v3.oas.annotations.Operation(summary="Impact")
    public Map<String,Long> impact() { return reporting.publicImpact(); }
}
