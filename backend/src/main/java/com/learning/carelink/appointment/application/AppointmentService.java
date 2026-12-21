package com.learning.carelink.appointment.application;

import com.learning.carelink.appointment.domain.AppointmentTransitions;
import com.learning.carelink.common.config.CarelinkProperties;
import com.learning.carelink.common.security.ClinicalScope;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.appointment.domain.AppointmentStatus;
import com.learning.carelink.appointment.domain.AppointmentRepository;
import lombok.RequiredArgsConstructor;
import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.patient.application.PatientProfileService;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.appointment.api.BookingRequestDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.learning.carelink.common.error.AppointmentLimitExceededException;
import com.learning.carelink.scheduling.domain.AvailabilitySlot;
import com.learning.carelink.scheduling.application.SlotAccessService;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.doctor.application.DoctorProfileService;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.NotificationTemplate;
import java.util.List;
@Service
@RequiredArgsConstructor

public class AppointmentService {
    private final AccountAccessService accountRepository;
    private final DoctorProfileService doctorProfileRepository;
    private final PatientProfileService patientProfileRepository;
    private final AppointmentRepository appointmentRepository;
    private final SlotAccessService availabilitySlotRepository;
    private final EmailNotifications notifications;
    private final com.learning.carelink.scheduling.application.CheckoutHoldService holds;
    private final com.learning.carelink.common.config.CarelinkProperties properties;
    private final com.learning.carelink.common.observability.OperationalMetrics metrics;

    @Transactional
    public Appointment bookAppointment(String email, BookingRequestDto dto) {
        return bookAppointment(email,dto,null);
    }

    @Transactional
    public Appointment bookAppointment(String email,BookingRequestDto dto,Long dependentId) {
        return bookAppointment(email,dto,dependentId,Appointment.VisitMode.IN_PERSON);
    }

    @Transactional
    public Appointment bookAppointment(String email,BookingRequestDto dto,Long dependentId,Appointment.VisitMode mode){
       Account account =  accountRepository.findByEmailForUpdate(email)
       .orElseThrow(()->new ResourceNotFoundException("Account not found"));

       PatientProfile patient = patientProfileRepository.findByAccountId(account.getId()).orElseThrow(()-> new ResourceNotFoundException("Patient not found"));
       long pendingCount = appointmentRepository.countByPatientIdAndStatus(patient.getId(), AppointmentStatus.PENDING);
       if(pendingCount >= properties.booking().maxPending()){
        metrics.bookingConflict();
        throw new AppointmentLimitExceededException("Maximum of " + properties.booking().maxPending() + " pending appointments allowed.");
       }
       AvailabilitySlot slot = availabilitySlotRepository.findByIdForUpdate(dto.getSlotId())
       .orElseThrow(()-> new ResourceNotFoundException("Slot not found"));
        if (!slot.getStartTime().isAfter(java.time.LocalDateTime.now())) {
            throw new IllegalArgumentException("This appointment time has already passed.");
        }
        if (slot.getStartTime().isAfter(java.time.LocalDateTime.now().plusDays(properties.booking().horizonDays()))) {
            throw new IllegalArgumentException("Choose an appointment within the booking horizon.");
        }
        if(slot.isBooked() || slot.isWithdrawn()){
            metrics.bookingConflict();
            throw new IllegalArgumentException("Slot is already booked");
        }
        if(!availabilitySlotRepository.supportsMode(slot.getId(),mode.name())) throw new IllegalArgumentException("Appointment mode is unavailable.");
        try {holds.consume(account.getId(),slot.getId());}
        catch(org.springframework.web.server.ResponseStatusException ex){if(ex.getStatusCode().value()==409) metrics.bookingConflict();throw ex;}
        DoctorProfile doctor = slot.getDoctor();
        if (!doctor.getAccount().canPractice() || !availabilitySlotRepository.hasBookableMembership(slot.getId())) throw new IllegalArgumentException("This doctor is no longer available.");
        Appointment appointment = Appointment.builder()
        .patient(patient)
        .dependentId(dependentId)
        .mode(mode)
        .doctor(doctor)
        .slot(slot)
        .reasonForVisit(dto.getReasonForVisit())
        .status(AppointmentStatus.PENDING)
        .consultationFeeSnapshot(availabilitySlotRepository.feeForSlot(slot.getId()))
        .build();

        slot.setBooked(true);
        availabilitySlotRepository.save(slot);
        Appointment saved = appointmentRepository.save(appointment);
        notifications.appointmentChanged(saved, NotificationTemplate.APPOINTMENT_BOOKED);
        metrics.bookingCreated();
        return saved;
    }

    @Transactional
    public void cancelAppointment(String email, Long appointmentId) {
        cancelAppointment(email,appointmentId,null);
    }

    @Transactional
    public void cancelAppointment(String email,Long appointmentId,String reason) {

        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found."));

        String patientEmail = appointment.getPatient().getAccount().getEmail();
        String doctorEmail = appointment.getDoctor().getAccount().getEmail();

        if (!patientEmail.equalsIgnoreCase(email) && !doctorEmail.equalsIgnoreCase(email)) {
            throw new org.springframework.security.access.AccessDeniedException("Not your appointment.");
        }

        com.learning.carelink.appointment.domain.AppointmentTransitions.transition(appointment, AppointmentStatus.CANCELLED);
        appointment.setCancelledBy(patientEmail.equalsIgnoreCase(email)?appointment.getPatient().getAccount().getId():appointment.getDoctor().getAccount().getId());
        appointment.setCancelReason(reason);
        appointment.setCancelledAt(java.time.Instant.now());
        boolean doctorCancelled=doctorEmail.equalsIgnoreCase(email);
        appointment.setCancellationPolicy(doctorCancelled?Appointment.CancellationPolicy.DOCTOR_CANCELLED:
            appointment.getSlot().getStartTime().isBefore(java.time.LocalDateTime.now().plusHours(properties.booking().cancellationWindowHours()))
                ?Appointment.CancellationPolicy.PATIENT_LATE:Appointment.CancellationPolicy.PATIENT_FREE);

        AvailabilitySlot slot = availabilitySlotRepository.findByIdForUpdate(appointment.getSlot().getId()).orElseThrow();
        slot.setBooked(false);
        availabilitySlotRepository.save(slot);

        appointmentRepository.save(appointment);
        notifications.appointmentChanged(appointment,doctorCancelled?NotificationTemplate.DOCTOR_CANCELLED_REBOOK:NotificationTemplate.APPOINTMENT_CANCELLED);
    }

    @Transactional
    public Appointment reschedule(String email,Long oldId,Long newSlotId,String reason) {
        Account patient=accountRepository.findByEmailForUpdate(email).orElseThrow(()->new ResourceNotFoundException("Account not found."));
        Appointment old=appointmentRepository.findByIdForUpdate(oldId).orElseThrow(()->new ResourceNotFoundException("Appointment not found."));
        if(!old.getPatient().getAccount().getId().equals(patient.getId()))
            throw new org.springframework.security.access.AccessDeniedException("Not your appointment.");
        if(old.getSlot().getId().equals(newSlotId)) throw new IllegalArgumentException("Choose a different slot.");
        com.learning.carelink.appointment.domain.AppointmentTransitions.transition(old,AppointmentStatus.RESCHEDULED);
        old.setCancelledBy(patient.getId());
        old.setCancelReason(reason);
        old.setCancelledAt(java.time.Instant.now());
        old.setCancellationPolicy(Appointment.CancellationPolicy.RESCHEDULED);
        AvailabilitySlot prior=availabilitySlotRepository.findByIdForUpdate(old.getSlot().getId()).orElseThrow();
        prior.setBooked(false);
        notifications.appointmentChanged(old,NotificationTemplate.APPOINTMENT_RESCHEDULED);
        return bookAppointment(email,new BookingRequestDto(newSlotId,old.getReasonForVisit()==null?reason:old.getReasonForVisit()),old.getDependentId(),old.getMode());
    }

    public List<Appointment> getPatientAppointments(String email,int page,int size) {

        Account account = accountRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found."));

        if (account.getRole().name().equals("PATIENT")) {
            PatientProfile patient = patientProfileRepository.findByAccountId(account.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Patient profile not found."));
            return appointmentRepository.findByPatientId(patient.getId(), page(page,size)).getContent();
        }

        if (account.getRole().name().equals("DOCTOR")) {
            DoctorProfile doctor = doctorProfileRepository.findByAccountId(account.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found."));
            return appointmentRepository.findByDoctorId(doctor.getId(), page(page,size)).getContent();
        }

        throw new IllegalArgumentException("Unsupported account role.");
    }

    public List<Appointment> getAllAppointments(Account administrator,int page,int size) {
        return appointmentRepository.findByHospitalId(com.learning.carelink.common.security.ClinicalScope.hospital(administrator), page(page,size)).getContent();
    }
    private static org.springframework.data.domain.PageRequest page(int page,int size) {
        return com.learning.carelink.common.api.PageResponse.request(page,size,org.springframework.data.domain.Sort.by("id"));
    }
}
