package com.learning.carelink.scheduling.api;

import com.learning.carelink.common.api.ApiViews;

import com.learning.carelink.common.api.ApiViewMapper;
import com.learning.carelink.common.api.ApiViews.SlotSummary;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.scheduling.application.ScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/schedule")
@RequiredArgsConstructor
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final ApiViewMapper mapper;

    @PostMapping("/slots")
    @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Create slot")
    public ResponseEntity<Void> createSlot(
            @AuthenticationPrincipal AccountUserDetails user,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) // json to java Datetime object 
            LocalDateTime start,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime end) {

        scheduleService.createSlot(user.getUsername(), start, end);

        return ResponseEntity.ok().build();
    }

    @GetMapping("/slots/{doctorId}")
    @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Get available slots")
    public ResponseEntity<List<SlotSummary>> getAvailableSlots(
            @PathVariable Long doctorId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) {

        return ResponseEntity.ok(
                scheduleService.getAvailableSlots(doctorId,page,size).stream().map(mapper::slot).toList());
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Get my slots")
    public ResponseEntity<List<SlotSummary>> getMySlots(
            @AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="100") int size) {

        return ResponseEntity.ok(
                scheduleService.getDoctorSlots(user.getUsername(),page,size).stream().map(mapper::slot).toList());
    }
}
