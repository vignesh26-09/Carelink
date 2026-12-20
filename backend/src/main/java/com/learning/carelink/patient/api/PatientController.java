package com.learning.carelink.patient.api;

import com.learning.carelink.common.api.ApiViews;

import com.learning.carelink.common.api.ApiViewMapper;
import com.learning.carelink.common.api.ApiViews.PatientSummary;
import com.learning.carelink.common.security.AccountUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.learning.carelink.patient.application.PatientService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/patients")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
public class PatientController {

    private final PatientService patientService;
    private final ApiViewMapper mapper;

    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary="Get all patients")
    public ResponseEntity<List<PatientSummary>> getAllPatients(@AuthenticationPrincipal AccountUserDetails user, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="100") int size) {
        return ResponseEntity.ok(patientService.getAllPatients(user.getAccount(),page,size).stream().map(mapper::patient).toList());
    }

    @DeleteMapping("/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Delete patient")
    public ResponseEntity<Void> deletePatient(@AuthenticationPrincipal AccountUserDetails user, @PathVariable Long id) {
        patientService.deletePatient(user.getAccount(), id);
        return ResponseEntity.noContent().build();
    }
}
