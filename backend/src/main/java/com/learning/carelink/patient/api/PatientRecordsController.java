package com.learning.carelink.patient.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.patient.application.PatientRecordsService;
import com.learning.carelink.patient.application.PatientRecordsService.*;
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
public class PatientRecordsController {
    private final PatientRecordsService records;
    public record HistoryRequest(@NotNull @PastOrPresent LocalDate date,@NotNull Category category,
        @NotBlank @Size(max=3000) String description) {}

    @GetMapping("/medical-records")
    @io.swagger.v3.oas.annotations.Operation(summary="Timeline")
    public PageResponse<TimelineItem> timeline(@AuthenticationPrincipal AccountUserDetails user,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return records.timeline(user.getAccount().getId(),page,size);
    }

    @GetMapping("/medical-history")
    @io.swagger.v3.oas.annotations.Operation(summary="History")
    public PageResponse<History> history(@AuthenticationPrincipal AccountUserDetails user,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return records.history(user.getAccount().getId(),page,size);
    }
    @PostMapping("/medical-history") @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Add")
    public History add(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody HistoryRequest request) {
        return records.addHistory(user.getAccount().getId(),request.date(),request.category(),request.description());
    }
    @PutMapping("/medical-history/{id}")
    @io.swagger.v3.oas.annotations.Operation(summary="Update")
    public History update(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody HistoryRequest request) {
        return records.updateHistory(user.getAccount().getId(),id,request.date(),request.category(),request.description());
    }
    @DeleteMapping("/medical-history/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Delete")
    public void delete(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        records.deleteHistory(user.getAccount().getId(),id);
    }
    @PostMapping("/data-export-requests") @ResponseStatus(HttpStatus.ACCEPTED)
    @io.swagger.v3.oas.annotations.Operation(summary="Export")
    public DataRequest export(@AuthenticationPrincipal AccountUserDetails user) {
        return records.request(user.getAccount().getId(),RequestKind.EXPORT);
    }
    @PostMapping("/deletion-requests") @ResponseStatus(HttpStatus.ACCEPTED)
    @io.swagger.v3.oas.annotations.Operation(summary="Deletion")
    public DataRequest deletion(@AuthenticationPrincipal AccountUserDetails user) {
        return records.request(user.getAccount().getId(),RequestKind.DELETION);
    }
    @GetMapping("/data-requests")
    @io.swagger.v3.oas.annotations.Operation(summary="Requests")
    public PageResponse<DataRequest> requests(@AuthenticationPrincipal AccountUserDetails user,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return records.requests(user.getAccount().getId(),page,size);
    }
}
