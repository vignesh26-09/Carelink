package com.learning.carelink.appointment.application;

import com.learning.carelink.billing.application.CarePlanService;
import com.learning.carelink.common.application.IdempotencyService;

import com.learning.carelink.appointment.api.BookingRequestDto;
import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.appointment.api.VersionedAppointment;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.scheduling.domain.AvailabilitySlot;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.appointment.domain.AppointmentRepository;
import com.learning.carelink.scheduling.application.SlotAccessService;
import com.learning.carelink.doctor.application.DoctorProfileService;
import com.learning.carelink.common.security.ClinicalScope;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VersionedAppointmentService {
    private final AppointmentRepository appointments;
    private final com.learning.carelink.common.config.CarelinkProperties properties;
    private final SlotAccessService slots;
    private final DoctorProfileService doctors;
    private final AppointmentService booking;
    private final CarePlanService billing;
    private final IdempotencyService idempotency;
    private final com.learning.carelink.patient.application.PatientFamilyService family;
    private final com.learning.carelink.account.application.AccountAccessService accounts;
    private final com.learning.carelink.consultation.application.ConsultationService consultations;
    private final com.learning.carelink.consultation.application.ClinicalRecordService records;
    private final com.learning.carelink.billing.application.InvoiceLedger ledger;
    private final com.learning.carelink.storage.application.PatientDocumentService documents;

    public int cancellationWindowHours() { return properties.booking().cancellationWindowHours(); }

    public record Slot(UUID id,Instant startsAt,Instant endsAt) {}
    public record Mutation(UUID id,String status) {}

    @Transactional(readOnly=true)
    public PageResponse<Slot> openSlots(UUID doctorId,UUID membershipId,int page,int size) {
        var doctor=doctors.findByPublicId(doctorId).orElseThrow(()->new ResourceNotFoundException("Doctor not found."));
        var request=PageResponse.request(page,size,Sort.by("startTime","id"));
        var result=membershipId==null?slots.findOpen(doctor.getId(),LocalDateTime.now(),request)
            :slots.findOpenForMembership(doctor.getId(),membershipId,LocalDateTime.now(),request);
        return PageResponse.from(result.map(s->new Slot(s.getPublicId(),utc(s.getStartTime()),utc(s.getEndTime()))));
    }

    @Transactional(readOnly=true)
    public PageResponse<Slot> rescheduleSlots(Account patient,UUID appointmentId,int page,int size) {
        var visit=owned(patient,appointmentId);
        var request=PageResponse.request(page,size,Sort.by("startTime","id"));
        return PageResponse.from(slots.findOpenForOriginalMembership(visit.getDoctor().getId(),visit.getSlot().getMembershipId(),LocalDateTime.now(),request)
            .map(s->new Slot(s.getPublicId(),utc(s.getStartTime()),utc(s.getEndTime()))));
    }

    @Transactional(readOnly=true)
    public PageResponse<Slot> staffSlots(Account staff,UUID doctorId,int page,int size) {
        var request=PageResponse.request(page,size,Sort.by("startTime","id"));
        return PageResponse.from(slots.findOpenForHospital(doctorId,ClinicalScope.staffHospital(staff),LocalDateTime.now(),request)
            .map(s->new Slot(s.getPublicId(),utc(s.getStartTime()),utc(s.getEndTime()))));
    }

    public com.learning.carelink.patient.application.PatientFamilyService.WalkInPatient staffPatient(Account staff,String email) {
        ClinicalScope.staffHospital(staff);
        return family.verifiedPatient(email);
    }

    @Transactional(readOnly=true)
    public PageResponse<VersionedAppointment> list(Account actor,int page,int size) {
        var request=PageResponse.request(page,size,Sort.by("id").descending());
        Page<Appointment> result=switch(actor.getRole()) {
            case PATIENT -> appointments.findByPatientAccountId(actor.getId(),request);
            case DOCTOR -> appointments.findByDoctorAccountId(actor.getId(),request);
            case CLINIC_ADMIN -> appointments.findByHospitalId(ClinicalScope.hospital(actor),request);
            case STAFF -> appointments.findByHospitalId(ClinicalScope.staffHospital(actor),request);
        };
        var ids=result.getContent().stream().map(Appointment::getDependentId).filter(java.util.Objects::nonNull).distinct().toList();
        var dependents=family.dependentsByInternalIds(ids);
        return PageResponse.from(result.map(a->view(a,actor.getRole()==Role.PATIENT || actor.getRole()==Role.DOCTOR,a.getDependentId()==null?null:dependents.get(a.getDependentId()))));
    }

    @Transactional(readOnly=true)
    public VersionedAppointment detail(Account actor,UUID id) {
        return view(owned(actor,id),actor.getRole()==Role.PATIENT || actor.getRole()==Role.DOCTOR);
    }

    @Transactional
    public Mutation book(Account actor,UUID slotId,UUID dependentId,String reason,Appointment.VisitMode mode,java.util.List<UUID> documentIds,String key) {
        var attachments=documentIds==null?java.util.List.<UUID>of():documentIds.stream().distinct().sorted().toList();
        return idempotency.execute(actor.getId(),"BOOK",key,slotId+"|"+dependentId+"|"+mode+"|"+reason+"|"+attachments,Mutation.class,()->{
            var slot=slots.findByPublicId(slotId).orElseThrow(()->new ResourceNotFoundException("Slot not found."));
            var result=booking.bookAppointment(actor.getEmail(),new BookingRequestDto(slot.getId(),reason),family.ownedDependentId(actor.getId(),dependentId),mode);
            documents.attach(actor.getId(),result.getId(),attachments);
            return new Mutation(result.getPublicId(),"REQUESTED");
        });
    }

    @Transactional
    public Mutation cancel(Account actor,UUID id,String reason,String key) {
        return idempotency.execute(actor.getId(),"CANCEL",key,id+"|"+reason,Mutation.class,()->{
            var appointment=owned(actor,id);
            booking.cancelAppointment(actor.getEmail(),appointment.getId(),reason);
            return new Mutation(id,"CANCELLED");
        });
    }

    @Transactional
    public Mutation pay(Account actor,UUID id,String key) {
        return idempotency.execute(actor.getId(),"DEMO_PAY",key,id.toString(),Mutation.class,()->{
            var appointment=owned(actor,id);
            var invoice=billing.demoPay(actor.getEmail(),appointment.getId());
            return new Mutation(id,invoice.getStatus()==com.learning.carelink.billing.domain.InvoiceStatus.DEMO_PAID?"PAID":invoice.getStatus().name());
        });
    }

    @Transactional
    public Mutation reschedule(Account patient,UUID appointmentId,UUID newSlotId,String reason,String key) {
        return idempotency.execute(patient.getId(),"RESCHEDULE",key,appointmentId+"|"+newSlotId+"|"+reason,Mutation.class,()->{
            var old=owned(patient,appointmentId);
            var slot=slots.findByPublicId(newSlotId).orElseThrow(()->new ResourceNotFoundException("Slot not found."));
            var replacement=booking.reschedule(patient.getEmail(),old.getId(),slot.getId(),reason);
            documents.copyAttachments(old.getId(),replacement.getId());
            return new Mutation(replacement.getPublicId(),"REQUESTED");
        });
    }

    @Transactional
    public Mutation walkIn(Account staff,UUID patientId,UUID slotId,String reason,String key) {
        String hospital=ClinicalScope.staffHospital(staff);
        return idempotency.execute(staff.getId(),"WALK_IN",key,patientId+"|"+slotId+"|"+reason,Mutation.class,()->{
            var slot=slots.findByPublicId(slotId).orElseThrow(()->new ResourceNotFoundException("Slot not found."));
            if(!slots.belongsToHospital(slot.getId(),hospital)) throw new AccessDeniedException("Slot belongs to another hospital.");
            var patient=accounts.findByIdForUpdate(family.patientAccountId(patientId)).orElseThrow();
            if(!patient.isActive()||!patient.isVerified()||patient.getRole()!=Role.PATIENT)
                throw new IllegalArgumentException("Patient must have an active verified account.");
            var result=booking.bookAppointment(patient.getEmail(),new BookingRequestDto(slot.getId(),reason));
            return new Mutation(result.getPublicId(),"REQUESTED");
        });
    }

    @Transactional
    public Mutation checkIn(Account actor,UUID id) {
        var appointment=owned(actor,id);
        var locked=appointments.findByIdForUpdate(appointment.getId()).orElseThrow();
        com.learning.carelink.appointment.domain.AppointmentTransitions.transition(locked,
            com.learning.carelink.appointment.domain.AppointmentStatus.CHECKED_IN);
        return new Mutation(id,"CHECKED_IN");
    }

    public Mutation confirm(Account doctor,UUID id) {
        consultations.approveAppointment(doctor.getEmail(),owned(doctor,id).getId());
        return new Mutation(id,"CONFIRMED");
    }

    public Mutation start(Account doctor,UUID id) {
        consultations.startConsultation(doctor.getEmail(),owned(doctor,id).getId());
        return new Mutation(id,"IN_PROGRESS");
    }

    public Mutation complete(Account doctor,UUID id,com.learning.carelink.consultation.api.CarePlanDto request) {
        billing.complete(doctor.getEmail(),owned(doctor,id).getId(),request);
        return new Mutation(id,"COMPLETED");
    }

    public Mutation accept(Account patient,UUID id) {
        billing.accept(patient.getEmail(),owned(patient,id).getId());
        return new Mutation(id,"ACCEPTED");
    }

    public com.learning.carelink.consultation.application.ClinicalRecordService.ConsultationView consultation(Account actor,UUID id) {
        return records.detail(owned(actor,id).getId());
    }
    public com.learning.carelink.billing.application.InvoiceLedger.InvoiceDetails invoice(Account actor,UUID id) {
        return ledger.detail(owned(actor,id).getId());
    }
    public PageResponse<com.learning.carelink.billing.application.InvoiceLedger.InvoiceSummary> invoices(Account patient,int page,int size) {
        return ledger.patientInvoices(patient.getId(),page,size);
    }

    @Transactional(readOnly=true)
    public java.util.List<com.learning.carelink.storage.application.PatientDocumentService.Document> attachments(Account actor,UUID id) {
        return documents.appointmentDocuments(owned(actor,id).getId());
    }
    @Transactional(readOnly=true)
    public com.learning.carelink.storage.application.PatientDocumentService.Download attachment(Account actor,UUID id,UUID documentId) {
        return documents.appointmentDownload(owned(actor,id).getId(),documentId);
    }

    private Appointment owned(Account actor,UUID id) {
        var appointment=appointments.findByPublicId(id).orElseThrow(()->new ResourceNotFoundException("Appointment not found."));
        boolean allowed=switch(actor.getRole()) {
            case PATIENT -> appointment.getPatient().getAccount().getId().equals(actor.getId());
            case DOCTOR -> appointment.getDoctor().getAccount().getId().equals(actor.getId());
            case CLINIC_ADMIN -> java.util.Objects.equals(ClinicalScope.hospital(actor),appointment.getHospitalId());
            case STAFF -> ClinicalScope.staffHospital(actor).equals(appointment.getHospitalId());
        };
        if (!allowed) throw new AccessDeniedException("Appointment is outside your access scope.");
        return appointment;
    }

    private VersionedAppointment view(Appointment appointment,boolean clinical) {
        return view(appointment,clinical,family.dependentByInternalId(appointment.getDependentId()));
    }
    private VersionedAppointment view(Appointment appointment,boolean clinical,com.learning.carelink.patient.application.PatientFamilyService.Dependent dependent) {
        AvailabilitySlot slot=appointment.getSlot();
        String status=appointment.getStatus().name().equals("PENDING")?"REQUESTED":appointment.getStatus().name();
        var fee=appointment.getConsultationFeeSnapshot();
        return new VersionedAppointment(appointment.getPublicId(),status,appointment.getPatient().getFullName(),
            dependent==null?null:dependent.id(),dependent==null?null:dependent.fullName(),appointment.getDoctor().getFullName(),slot.getPublicId(),utc(slot.getStartTime()),utc(slot.getEndTime()),
            clinical?appointment.getReasonForVisit():null,fee==null?null:fee.toPlainString(),"INR",appointment.getMode().name());
    }

    private static Instant utc(LocalDateTime value) { return value.toInstant(ZoneOffset.UTC); }
}
