package com.learning.carelink.hospital.api;

import com.learning.carelink.common.api.ApiViews;
import com.learning.carelink.hospital.application.HospitalService;

import com.learning.carelink.common.api.ApiViews.HospitalSummary;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/hospitals")
@RequiredArgsConstructor
public class HospitalController {
    private final com.learning.carelink.hospital.application.HospitalService hospitals;

    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary="List")
    public List<HospitalSummary> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) { return hospitals.list(page,size); }

    @PostMapping
    @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Add")
    public HospitalSummary add(@Valid @RequestBody Details record) {
        return hospitals.add(record.name(),record.place(),record.focus());
    }

    public record Details(@NotBlank @Size(max = 120) String name,
                          @NotBlank @Size(max = 120) String place,
                          @NotBlank @Size(max = 120) String focus) {}
}
