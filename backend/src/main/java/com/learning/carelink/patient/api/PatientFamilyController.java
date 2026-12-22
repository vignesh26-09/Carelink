package com.learning.carelink.patient.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.patient.application.PatientFamilyService;
import com.learning.carelink.patient.application.PatientFamilyService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/patient")
@PreAuthorize("hasRole('PATIENT')")
@RequiredArgsConstructor
public class PatientFamilyController {
    private final PatientFamilyService family;
    public record DependentRequest(@NotBlank @Size(max=100) String fullName,@NotBlank @Size(max=32) String relation,
                                   @NotNull @PastOrPresent LocalDate dateOfBirth,@Size(max=32) String gender) {}
    public record ContactRequest(@NotBlank @Size(max=100) String fullName,@NotBlank @Size(max=32) String relation,
                                 @NotBlank @Size(max=32) String phone) {}
    @io.swagger.v3.oas.annotations.media.Schema(name="PatientProfileRequest")
    public record ProfileRequest(@NotBlank @Size(max=100) String fullName,@PastOrPresent LocalDate dateOfBirth,
            @Size(max=32) String gender,@NotBlank @Pattern(regexp="(?:A|B|AB|O)[+-]|Unknown") String bloodGroup,
            @Size(max=32) String phone,@Size(max=500) String address,@Size(max=2000) String allergies,@Size(max=2000) String conditions) {}
    public record ConsentRequest(@NotBlank String type,@NotBlank @Size(max=32) String version) {}

    @GetMapping("/profile")
    @io.swagger.v3.oas.annotations.Operation(summary="Profile")
    public Profile profile(@AuthenticationPrincipal AccountUserDetails user) { return family.profile(user.getAccount().getId()); }
    @PutMapping("/profile")
    @io.swagger.v3.oas.annotations.Operation(summary="Update")
    public Profile update(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody ProfileRequest request) {
        return family.updateProfile(user.getAccount().getId(),request.fullName(),request.dateOfBirth(),request.gender(),
            request.bloodGroup(),request.phone(),request.address(),request.allergies(),request.conditions());
    }
    @GetMapping("/consents")
    @io.swagger.v3.oas.annotations.Operation(summary="Accepted consent versions")
    public PageResponse<Consent> consents(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return family.consents(user.getAccount().getId(),page,size);
    }
    @PostMapping("/consents") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Consent")
    public void consent(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody ConsentRequest request) {
        family.acceptConsent(user.getAccount().getId(),request.type(),request.version());
    }
    @GetMapping("/dependents")
    @io.swagger.v3.oas.annotations.Operation(summary="Dependents")
    public PageResponse<Dependent> dependents(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return family.dependents(user.getAccount().getId(),page,size);
    }
    @PostMapping("/dependents") @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Add dependent")
    public Dependent addDependent(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody DependentRequest request) {
        return family.addDependent(user.getAccount().getId(),request.fullName(),request.relation(),request.dateOfBirth(),request.gender());
    }
    @PutMapping("/dependents/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Update dependent")
    public Dependent updateDependent(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody DependentRequest request) {
        return family.updateDependent(user.getAccount().getId(),id,request.fullName(),request.relation(),request.dateOfBirth(),request.gender());
    }
    @DeleteMapping("/dependents/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Remove dependent")
    public void removeDependent(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        family.removeDependent(user.getAccount().getId(),id);
    }
    @GetMapping("/emergency-contacts")
    @io.swagger.v3.oas.annotations.Operation(summary="Contacts")
    public PageResponse<EmergencyContact> contacts(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return family.contacts(user.getAccount().getId(),page,size);
    }
    @PostMapping("/emergency-contacts") @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Add contact")
    public EmergencyContact addContact(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody ContactRequest request) {
        return family.addContact(user.getAccount().getId(),request.fullName(),request.relation(),request.phone());
    }
    @PutMapping("/emergency-contacts/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Update contact")
    public EmergencyContact updateContact(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody ContactRequest request) {
        return family.updateContact(user.getAccount().getId(),id,request.fullName(),request.relation(),request.phone());
    }
    @DeleteMapping("/emergency-contacts/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Remove contact")
    public void removeContact(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        family.removeContact(user.getAccount().getId(),id);
    }
}
