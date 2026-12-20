package com.learning.carelink.consultation.application;

import com.learning.carelink.appointment.domain.AppointmentTransitions;
import com.learning.carelink.notification.domain.PendingEmail;
import com.learning.carelink.appointment.application.AppointmentAccessService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learning.carelink.account.domain.Account;
import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.appointment.domain.AppointmentStatus;
import com.learning.carelink.common.error.ResourceNotFoundException;
import com.learning.carelink.account.application.AccountAccessService;
import com.learning.carelink.doctor.application.DoctorProfileService;
import java.util.List;
import com.fasterxml.jackson.core.type.TypeReference;
import java.io.IOException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import java.util.Set;
import org.springframework.stereotype.Service;
import com.learning.carelink.notification.application.EmailNotifications;
import com.learning.carelink.notification.domain.PendingEmail.Event;
@Service
@RequiredArgsConstructor
public class ConsultationService {
    private final AppointmentAccessService appointmentRepository;
    private final DoctorProfileService doctorProfileRepository;
    private final AccountAccessService accountRepository;
    private final EmailNotifications notifications;
    private final ClinicalRecordService records;
    private static final Set<String> PROHIBITED_MEDICAIONS =Set.of(
      "cyanide" ,"arsenic","mercury","ricin"
    );

    @Transactional
    public void approveAppointment(String doctorEmail, Long appointmentId){
        Appointment appointment = getDoctorAppointment(doctorEmail, appointmentId);
        com.learning.carelink.appointment.domain.AppointmentTransitions.transition(appointment,AppointmentStatus.CONFIRMED);
        appointmentRepository.save(appointment);
        notifications.appointmentChanged(appointment, Event.APPOINTMENT_CONFIRMED);
    }

    @Transactional
    public void startConsultation(String doctorEmail , Long appointmentId){
        Appointment appointment = getDoctorAppointment(doctorEmail,appointmentId);
        com.learning.carelink.appointment.domain.AppointmentTransitions.transition(appointment,AppointmentStatus.IN_PROGRESS);
        appointmentRepository.save(appointment);
        records.started(appointmentId);
        notifications.appointmentChanged(appointment, Event.CONSULTATION_STARTED);
    }

    @Transactional
    public void finalizeConsultation (String doctorEmail , Long appointmentId, String diagnosis, String medicationJson){
     Appointment appointment = getDoctorAppointment(doctorEmail , appointmentId);
     if(appointment.getStatus() != AppointmentStatus.IN_PROGRESS){
        throw new IllegalArgumentException("Consultaion is not in progress");
     }
     if (diagnosis == null || diagnosis.isBlank()) throw new IllegalArgumentException("Diagnosis is required.");
     if (medicationJson == null || medicationJson.isBlank()){
        throw new IllegalArgumentException("Medication list cannot be empty");
     }
        ObjectMapper mapper = new ObjectMapper();
        List<String> medications;
        try {
            medications = mapper.readValue(medicationJson, new TypeReference<List<String>>() {});
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to parse medication list", e);
        }

     if (medications == null || medications.stream().anyMatch(m -> m == null || m.isBlank())) {
         throw new IllegalArgumentException("Medication entries cannot be blank.");
     }
     for(String medication : medications){
       if(PROHIBITED_MEDICAIONS.contains(medication.trim().toLowerCase())){
            throw new IllegalArgumentException("Prohibited medication detected:"+ medication);
        }
     }
     appointment.setDiagnosis(diagnosis);
     appointment.setMedications(String.join(",", medications));
     com.learning.carelink.appointment.domain.AppointmentTransitions.transition(appointment,AppointmentStatus.COMPLETED);
     appointmentRepository.save(appointment);
     records.completeLegacy(appointmentId,diagnosis,medications);
     notifications.appointmentChanged(appointment, Event.CONSULTATION_COMPLETED);
    }
      private Appointment getDoctorAppointment(String doctorEmail, Long appointmentId) {
        Account account = accountRepository.findByEmail(doctorEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Doctor account not found."));

        DoctorProfile doctor = doctorProfileRepository.findByAccountId(account.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor profile not found."));

        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found."));

        if (!appointment.getDoctor().getId().equals(doctor.getId())) {
            throw new org.springframework.security.access.AccessDeniedException("Not your appointment.");
        }

        if(appointment.getHospitalId()!=null && !doctorProfileRepository.canPracticeAt(doctor.getId(),appointment.getHospitalId()))
            throw new org.springframework.security.access.AccessDeniedException("Doctor membership is not approved at this hospital.");
        return appointment;
    }
}


