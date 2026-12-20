package com.learning.carelink.common.api;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.billing.domain.CareInvoice;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.hospital.domain.Hospital;
import com.learning.carelink.patient.domain.PatientProfile;
import com.learning.carelink.scheduling.domain.AvailabilitySlot;

import com.learning.carelink.common.api.ApiViews.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ApiViewMapper {
    AccountSummary account(Account account);
    @Mapping(target = "hospitalId", source = "account.hospitalId")
    DoctorDirectoryEntry directory(DoctorProfile doctor);
    DoctorSummary doctor(DoctorProfile doctor);
    PatientSummary patient(PatientProfile patient);
    ContactSummary contact(Account account);
    VisitPatient visitPatient(PatientProfile patient);
    SlotSummary slot(AvailabilitySlot slot);
    InvoiceSummary invoice(CareInvoice invoice);
    AppointmentSummary appointment(Appointment appointment);
    @Mapping(target="diagnosis",ignore=true)
    @Mapping(target="medications",ignore=true)
    @Mapping(target="reasonForVisit",ignore=true)
    @Mapping(target="invoice",ignore=true)
    AppointmentSummary administrativeAppointment(Appointment appointment);
    HospitalSummary hospital(Hospital hospital);
}
