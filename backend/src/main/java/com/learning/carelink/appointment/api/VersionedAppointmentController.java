package com.learning.carelink.appointment.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.appointment.api.VersionedAppointment;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.appointment.application.VersionedAppointmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class VersionedAppointmentController {
    private final VersionedAppointmentService appointments;
    public record Policy(int freeCancellationHours,String lateCancellationFee,String currency,boolean doctorCancellationFree) {}

    @GetMapping("/appointments/cancellation-policy") @PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Cancellation policy")
    public Policy cancellationPolicy() {
        return new Policy(appointments.cancellationWindowHours(),"0.00","INR",true);
    }
    public record Cancellation(@Size(max=255) String reason) {}
    public record Reschedule(@NotNull UUID slotId,@Size(max=255) String reason) {}
    public record Booking(@NotNull UUID slotId,UUID dependentId,com.learning.carelink.appointment.domain.Appointment.VisitMode mode,@NotBlank @Size(max=255) String reason,@Size(max=5) java.util.List<@NotNull UUID> documentIds) {}

    @GetMapping("/doctors/{id}/slots")
    @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Slots")
    public PageResponse<VersionedAppointmentService.Slot> slots(@PathVariable UUID id,@RequestParam(required=false) UUID membershipId,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return appointments.openSlots(id,membershipId,page,size);
    }
    @GetMapping("/appointments")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','CLINIC_ADMIN','HOSPITAL_ADMIN','STAFF')")
    @io.swagger.v3.oas.annotations.Operation(summary="List")
    public PageResponse<VersionedAppointment> list(@AuthenticationPrincipal AccountUserDetails user,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return appointments.list(user.getAccount(),page,size);
    }
    @GetMapping("/appointments/{id}")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR','CLINIC_ADMIN','HOSPITAL_ADMIN','STAFF')")
    @io.swagger.v3.oas.annotations.Operation(summary="Detail")
    public VersionedAppointment detail(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.detail(user.getAccount(),id);
    }
    @PostMapping("/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Book")
    public VersionedAppointmentService.Mutation book(@AuthenticationPrincipal AccountUserDetails user,
            @Valid @RequestBody Booking request,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return appointments.book(user.getAccount(),request.slotId(),request.dependentId(),request.reason(),request.mode()==null?com.learning.carelink.appointment.domain.Appointment.VisitMode.IN_PERSON:request.mode(),request.documentIds(),key);
    }
    @PostMapping("/appointments/{id}/cancel")
    @PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Cancel")
    public VersionedAppointmentService.Mutation cancel(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,
            @Valid @RequestBody(required=false) Cancellation request,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return appointments.cancel(user.getAccount(),id,request==null?null:request.reason(),key);
    }
    @GetMapping("/appointments/{id}/reschedule-slots") @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Available replacement times")
    public PageResponse<VersionedAppointmentService.Slot> rescheduleSlots(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return appointments.rescheduleSlots(user.getAccount(),id,page,size);
    }
    @GetMapping("/staff/slots") @PreAuthorize("hasRole('STAFF')")
    @io.swagger.v3.oas.annotations.Operation(summary="Hospital walk-in availability")
    public PageResponse<VersionedAppointmentService.Slot> staffSlots(@AuthenticationPrincipal AccountUserDetails user,@RequestParam UUID doctorId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return appointments.staffSlots(user.getAccount(),doctorId,page,size);
    }
    public record StaffPatientLookup(@NotBlank @jakarta.validation.constraints.Email @Size(max=254) String email) {}
    @PostMapping("/staff/patient-lookup") @PreAuthorize("hasRole('STAFF')")
    @io.swagger.v3.oas.annotations.Operation(summary="Find a verified patient by exact email for walk-in")
    public com.learning.carelink.patient.application.PatientFamilyService.WalkInPatient staffPatient(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody StaffPatientLookup request) {
        return appointments.staffPatient(user.getAccount(),request.email());
    }
    @PostMapping("/appointments/{id}/reschedule") @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Reschedule")
    public VersionedAppointmentService.Mutation reschedule(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,
            @Valid @RequestBody Reschedule request,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return appointments.reschedule(user.getAccount(),id,request.slotId(),request.reason(),key);
    }
    @PostMapping("/appointments/{id}/demo-pay")
    @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Pay")
    public VersionedAppointmentService.Mutation pay(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return appointments.pay(user.getAccount(),id,key);
    }
    public record WalkIn(@NotNull UUID patientId,@NotNull UUID slotId,@NotBlank @Size(max=255) String reason) {}

    @PostMapping("/staff/walk-in") @PreAuthorize("hasRole('STAFF')") @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Walk in")
    public VersionedAppointmentService.Mutation walkIn(@AuthenticationPrincipal AccountUserDetails user,@Valid @RequestBody WalkIn request,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        return appointments.walkIn(user.getAccount(),request.patientId(),request.slotId(),request.reason(),key);
    }
    @PostMapping("/appointments/{id}/check-in") @PreAuthorize("hasAnyRole('PATIENT','STAFF')")
    @io.swagger.v3.oas.annotations.Operation(summary="Check in")
    public VersionedAppointmentService.Mutation checkIn(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.checkIn(user.getAccount(),id);
    }
    @PostMapping("/appointments/{id}/confirm") @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm")
    public VersionedAppointmentService.Mutation confirm(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.confirm(user.getAccount(),id);
    }
    @PostMapping("/appointments/{id}/start") @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Start")
    public VersionedAppointmentService.Mutation start(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.start(user.getAccount(),id);
    }
    @PostMapping("/appointments/{id}/complete") @PreAuthorize("hasRole('DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Complete")
    public VersionedAppointmentService.Mutation complete(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,
            @Valid @RequestBody com.learning.carelink.consultation.api.CarePlanDto request) {
        return appointments.complete(user.getAccount(),id,request);
    }
    @PostMapping("/appointments/{id}/accept") @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Accept")
    public VersionedAppointmentService.Mutation accept(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.accept(user.getAccount(),id);
    }
    @GetMapping("/appointments/{id}/attachments") @PreAuthorize("hasAnyRole('PATIENT','DOCTOR') and @access.canReadAppointment(#id)")
    @io.swagger.v3.oas.annotations.Operation(summary="Appointment attachments")
    public java.util.List<com.learning.carelink.storage.application.PatientDocumentService.Document> attachments(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.attachments(user.getAccount(),id);
    }
    @GetMapping("/appointments/{id}/attachments/{documentId}") @PreAuthorize("hasAnyRole('PATIENT','DOCTOR') and @access.canReadAppointment(#id)")
    @io.swagger.v3.oas.annotations.Operation(summary="Download an appointment attachment")
    public org.springframework.http.ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> attachment(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@PathVariable UUID documentId) {
        var file=appointments.attachment(user.getAccount(),id,documentId);
        return org.springframework.http.ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
            .contentType(org.springframework.http.MediaType.parseMediaType(file.contentType())).contentLength(file.size())
            .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=carelink-attachment")
            .body(output->{try(var input=file.stream()){input.transferTo(output);}});
    }
    @GetMapping("/appointments/{id}/consultation") @PreAuthorize("hasAnyRole('PATIENT','DOCTOR') and @access.canReadAppointment(#id)")
    @io.swagger.v3.oas.annotations.Operation(summary="Consultation")
    public com.learning.carelink.consultation.application.ClinicalRecordService.ConsultationView consultation(
            @AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.consultation(user.getAccount(),id);
    }
    @GetMapping("/appointments/{id}/invoice") @PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
    @io.swagger.v3.oas.annotations.Operation(summary="Invoice")
    public com.learning.carelink.billing.application.InvoiceLedger.InvoiceDetails invoice(
            @AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return appointments.invoice(user.getAccount(),id);
    }
    @GetMapping("/patient/invoices") @PreAuthorize("hasRole('PATIENT')")
    @io.swagger.v3.oas.annotations.Operation(summary="Invoices")
    public PageResponse<com.learning.carelink.billing.application.InvoiceLedger.InvoiceSummary> invoices(
            @AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return appointments.invoices(user.getAccount(),page,size);
    }
}
