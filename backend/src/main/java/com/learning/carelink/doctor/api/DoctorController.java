package com.learning.carelink.doctor.api;

import com.learning.carelink.common.api.ApiViews;

import com.learning.carelink.common.api.ApiViewMapper;
import com.learning.carelink.common.api.ApiViews.DoctorDirectoryEntry;
import com.learning.carelink.common.api.ApiViews.DoctorSummary;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.doctor.api.RegisterDoctorDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import com.learning.carelink.common.security.AccountUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.learning.carelink.doctor.application.DoctorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/doctors")
@RequiredArgsConstructor
public class DoctorController {

    private final DoctorService doctorService;
    private final ApiViewMapper mapper;

    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary="Get all doctors")
    public ResponseEntity<List<DoctorDirectoryEntry>> getAllDoctors(
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="100") int size) {
        return ResponseEntity.ok(doctorService.directory(PageResponse.request(page,size,Sort.by("id"))).map(mapper::directory).getContent());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Add doctor")
    public DoctorSummary addDoctor(@AuthenticationPrincipal AccountUserDetails user, @Valid @RequestBody RegisterDoctorDto dto) {
        return mapper.doctor(doctorService.createDoctor(user.getAccount(),dto));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Delete doctor")
    public ResponseEntity<Void> deleteDoctor(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long id) {
        doctorService.deleteDoctor(user.getAccount(), id);
        return ResponseEntity.noContent().build();
    }
}
