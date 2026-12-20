package com.learning.carelink.scheduling.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.scheduling.application.AvailabilityRuleService;
import com.learning.carelink.scheduling.application.AvailabilityRuleService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/doctor/memberships")
@PreAuthorize("hasRole('DOCTOR')")
@RequiredArgsConstructor
public class AvailabilityRuleController {
    private final AvailabilityRuleService rules;
    public record RuleRequest(@Min(1) @Max(7) int weekday,@NotNull LocalTime start,@NotNull LocalTime end,
                              @Min(5) @Max(240) Integer slotMinutes,@NotNull LocalDate validFrom,LocalDate validTo) {}

    public record ExceptionRequest(@NotNull java.time.Instant startsAt,@NotNull java.time.Instant endsAt,
                                   @NotNull ExceptionType type,@Size(max=500) String note) {}

    @GetMapping("/{membership}/availability-exceptions")
    @io.swagger.v3.oas.annotations.Operation(summary="Exceptions")
    public PageResponse<ExceptionSummary> exceptions(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID membership,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return rules.exceptions(user.getAccount().getId(),membership,page,size);
    }
    @PostMapping("/{membership}/availability-exceptions")
    @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Add exception")
    public ExceptionSummary addException(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID membership,
            @Valid @RequestBody ExceptionRequest request) {
        return rules.addException(user.getAccount().getId(),membership,request.startsAt(),request.endsAt(),request.type(),request.note());
    }
    @DeleteMapping("/{membership}/availability-exceptions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Remove exception")
    public void removeException(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID membership,@PathVariable UUID id) {
        rules.removeException(user.getAccount().getId(),membership,id);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DOCTOR','PENDING_DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Memberships")
    public PageResponse<Membership> memberships(@AuthenticationPrincipal AccountUserDetails user,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return rules.memberships(user.getAccount().getId(),page,size);
    }
    @GetMapping("/{membership}/availability-rules")
    @io.swagger.v3.oas.annotations.Operation(summary="Rules")
    public PageResponse<Rule> rules(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID membership,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return rules.rules(user.getAccount().getId(),membership,page,size);
    }
    @PostMapping("/{membership}/availability-rules")
    @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Create")
    public Rule create(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID membership,@Valid @RequestBody RuleRequest request) {
        return rules.create(user.getAccount().getId(),membership,request.weekday(),request.start(),request.end(),
            request.slotMinutes(),request.validFrom(),request.validTo());
    }
    @DeleteMapping("/{membership}/availability-rules/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Remove")
    public void remove(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID membership,@PathVariable UUID id) {
        rules.remove(user.getAccount().getId(),membership,id);
    }
}
