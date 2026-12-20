package com.learning.carelink.appointment.api;

import com.learning.carelink.common.api.ApiViews;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.learning.carelink.appointment.api.BookingRequestDto;
import com.learning.carelink.common.api.ApiViewMapper;
import com.learning.carelink.common.api.ApiViews.AppointmentSummary;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.appointment.application.AppointmentService;
import java.util.List;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
public class AppointmentController {
    private final AppointmentService appointmentService;
    private final ApiViewMapper mapper;

    @PostMapping("/book")
    @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Book")
    public ResponseEntity<AppointmentSummary> book(@AuthenticationPrincipal AccountUserDetails user,
            @Valid @RequestBody BookingRequestDto dto) {
              var appointment = appointmentService.bookAppointment(user.getUsername(), dto);
        return ResponseEntity.ok(mapper.appointment(appointment));
    }
        @PutMapping("/cancel/{id}")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Cancel")
    public ResponseEntity<Void> cancel(
            @AuthenticationPrincipal AccountUserDetails user,
            @PathVariable Long id) {

        appointmentService.cancelAppointment(user.getUsername(), id);
        return ResponseEntity.noContent().build();
    }

        @GetMapping("/my")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Get my appointments")
    public ResponseEntity<List<AppointmentSummary>> getMyAppointments(
            @AuthenticationPrincipal AccountUserDetails user, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="100") int size) {

        var appointments =
                appointmentService.getPatientAppointments(user.getUsername(),page,size);

        return ResponseEntity.ok(appointments.stream().map(mapper::appointment).toList());
    }
       @GetMapping
    @PreAuthorize("hasAnyRole('CLINIC_ADMIN','HOSPITAL_ADMIN')")
    @io.swagger.v3.oas.annotations.Operation(summary="Get all appointments")
    public ResponseEntity<List<AppointmentSummary>> getAllAppointments(@AuthenticationPrincipal AccountUserDetails user, @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="100") int size) {

        var appointments =
                appointmentService.getAllAppointments(user.getAccount(),page,size);

        return ResponseEntity.ok(appointments.stream().map(mapper::administrativeAppointment).toList());
    }


}
