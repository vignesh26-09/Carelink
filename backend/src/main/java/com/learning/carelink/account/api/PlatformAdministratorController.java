package com.learning.carelink.account.api;

import com.learning.carelink.account.application.PlatformAdministratorService;
import com.learning.carelink.account.application.PlatformAdministratorService.Administrator;
import com.learning.carelink.common.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/platform/administrators")
@PreAuthorize("hasRole('MASTER_ADMIN')")
@RequiredArgsConstructor
public class PlatformAdministratorController {
    private final PlatformAdministratorService service;
    @io.swagger.v3.oas.annotations.media.Schema(name="PlatformAdministratorRequest")
    public record NewAdministrator(@NotBlank @Email @Size(max=254) String email,
        @NotBlank @Size(min=12,max=72) String password,@NotNull UUID hospitalId) {}
    public record Assignment(@NotNull UUID hospitalId) {}
    public record Active(@NotNull Boolean active) {}

    @GetMapping
    @io.swagger.v3.oas.annotations.Operation(summary="List")
    public PageResponse<Administrator> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return service.list(page,size);
    }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Create")
    public Administrator create(@Valid @RequestBody NewAdministrator request) {
        return service.create(request.email(),request.password(),request.hospitalId());
    }
    @PatchMapping("/{id}/hospital")
    @io.swagger.v3.oas.annotations.Operation(summary="Assign")
    public Administrator assign(@PathVariable UUID id,@Valid @RequestBody Assignment request) {
        return service.assign(id,request.hospitalId());
    }
    @PatchMapping("/{id}/status")
    @io.swagger.v3.oas.annotations.Operation(summary="Active")
    public Administrator active(@PathVariable UUID id,@Valid @RequestBody Active request) {
        return service.active(id,request.active());
    }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Deactivate")
    public void deactivate(@PathVariable UUID id) { service.active(id,false); }
}
