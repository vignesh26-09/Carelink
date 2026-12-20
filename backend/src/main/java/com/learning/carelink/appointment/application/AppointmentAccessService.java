package com.learning.carelink.appointment.application;

import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.appointment.domain.AppointmentRepository;
import com.learning.carelink.appointment.domain.AppointmentStatus;
import java.util.*;
import org.springframework.data.domain.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AppointmentAccessService {
    private final AppointmentRepository repository;

    public Optional<Appointment> findByIdForUpdate(Long id) { return repository.findByIdForUpdate(id); }
    public Appointment save(Appointment appointment) { return repository.save(appointment); }
    public boolean existsPatientInLegacyQueueOnly(Long id) { return repository.existsPatientInLegacyQueueOnly(id); }
    public record ImpactCounts(long patientsConsulted,long completedConsultations) {}
    public ImpactCounts countImpactByStatus(AppointmentStatus status) {
        var result=repository.countImpactByStatus(status);
        return new ImpactCounts(result.getPatientsConsulted(),result.getCompletedConsultations());
    }
}
