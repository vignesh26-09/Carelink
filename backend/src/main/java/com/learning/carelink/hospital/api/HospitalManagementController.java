package com.learning.carelink.hospital.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.hospital.application.HospitalManagementService;
import com.learning.carelink.hospital.application.HospitalManagementService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class HospitalManagementController {
    private final HospitalManagementService hospitals;
    public record HospitalRequest(@NotBlank @Size(max=120) String name,@NotBlank @Size(max=255) String address,
        @NotBlank @Size(max=120) String focus,@Size(max=32) String phone,@NotBlank @Size(max=64) String timezone) {}
    public record Active(@NotNull Boolean active) {}
    public record DepartmentRequest(@NotBlank @Size(max=120) String name,@Size(max=2000) String description) {}

    @GetMapping("/platform/hospitals") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Hospitals")
    public PageResponse<Hospital> hospitals(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return hospitals.hospitals(page,size);
    }
    @GetMapping("/platform/hospitals/{id}") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Hospital")
    public Hospital hospital(@PathVariable UUID id) { return hospitals.hospital(id); }
    @PostMapping("/platform/hospitals") @PreAuthorize("hasRole('MASTER_ADMIN')") @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Create")
    public Hospital create(@Valid @RequestBody HospitalRequest request) {
        return hospitals.create(request.name(),request.address(),request.focus(),request.phone(),request.timezone());
    }
    @PutMapping("/platform/hospitals/{id}") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Update")
    public Hospital update(@PathVariable UUID id,@Valid @RequestBody HospitalRequest request) {
        return hospitals.update(id,request.name(),request.address(),request.focus(),request.phone(),request.timezone());
    }
    @PatchMapping("/platform/hospitals/{id}/status") @PreAuthorize("hasRole('MASTER_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Active")
    public Hospital active(@PathVariable UUID id,@Valid @RequestBody Active request) {
        return hospitals.setActive(id,request.active());
    }
    @DeleteMapping("/platform/hospitals/{id}") @PreAuthorize("hasRole('MASTER_ADMIN')") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Deactivate")
    public void deactivate(@PathVariable UUID id) { hospitals.setActive(id,false); }

    @GetMapping("/admin/hospital") @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Own hospital")
    public Hospital ownHospital(@AuthenticationPrincipal AccountUserDetails user) {
        return hospitals.ownHospital(user.getAccount());
    }

    @PutMapping("/admin/hospital") @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Update own hospital")
    public Hospital updateOwnHospital(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody HospitalRequest request) {
        return hospitals.updateOwnHospital(user.getAccount(),request.name(),request.address(),request.focus(),request.phone(),request.timezone());
    }

    @GetMapping("/admin/departments") @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Departments")
    public PageResponse<Department> departments(@AuthenticationPrincipal AccountUserDetails user,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return hospitals.departments(user.getAccount(),page,size);
    }
    @PostMapping("/admin/departments") @PreAuthorize("hasRole('HOSPITAL_ADMIN')") @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Create department")
    public Department createDepartment(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody DepartmentRequest request) {
        return hospitals.createDepartment(user.getAccount(),request.name(),request.description());
    }
    @PutMapping("/admin/departments/{id}") @PreAuthorize("hasRole('HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Update department")
    public Department updateDepartment(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody DepartmentRequest request) {
        return hospitals.updateDepartment(user.getAccount(),id,request.name(),request.description());
    }
    @DeleteMapping("/admin/departments/{id}") @PreAuthorize("hasRole('HOSPITAL_ADMIN')") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Delete department")
    public void deleteDepartment(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        hospitals.deleteDepartment(user.getAccount(),id);
    }
}
