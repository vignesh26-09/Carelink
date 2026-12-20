package com.learning.carelink.account.api;

import com.learning.carelink.account.application.StaffService;
import com.learning.carelink.account.application.StaffService.Staff;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/staff")
@PreAuthorize("hasRole('HOSPITAL_ADMIN')")
@RequiredArgsConstructor
public class StaffController {
    private final StaffService staff;
    public record NewStaff(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(min=12,max=72) String password,
        @NotBlank @Size(max=100) String name,@Size(max=32) String phone,@Size(max=160) String qualification) {}
    public record Active(@NotNull Boolean active) {}

    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary="List")
    public PageResponse<Staff> list(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) { return staff.staff(user.getAccount(),page,size); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Create")
    public Staff create(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody NewStaff request) {
        return staff.create(user.getAccount(),request.email(),request.password(),request.name(),request.phone(),request.qualification());
    }
    @PatchMapping("/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Active")
    public Staff active(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody Active request) {
        return staff.setActive(user.getAccount(),id,request.active());
    }
}
