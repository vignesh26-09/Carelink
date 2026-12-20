package com.learning.carelink.account.application;

import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.doctor.application.DoctorProfileService;
import com.learning.carelink.patient.application.PatientProfileService;
import com.learning.carelink.storage.application.CertificateService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountProfileService {
    private final com.learning.carelink.patient.application.PatientProfileService patients;
    private final com.learning.carelink.doctor.application.DoctorProfileService doctors;
    private final com.learning.carelink.storage.application.CertificateService certificates;

    private final com.learning.carelink.doctor.application.DoctorApprovalService approvals;

    public java.util.Map<String, Object> me(
            com.learning.carelink.common.security.AccountUserDetails user) {
        var profile = new java.util.LinkedHashMap<String,Object>();
        profile.put("email", user.getUsername());
        profile.put("role", user.getAccount().getRole());
        profile.put("doctorApproved", user.getAccount().isDoctorApproved());
        profile.put("masterAdmin", user.getAccount().isMasterAdmin());
        profile.put("hospitalId", user.getAccount().getHospitalId());
        profile.put("emailVerified", user.getAccount().isVerified());
        profile.put("contactNumber", user.getAccount().getContactNumber());
        profile.put("qualification", user.getAccount().getQualification());
        profile.put("fullName", user.getAccount().getAdministratorName() == null
                ? "Clinic administrator" : user.getAccount().getAdministratorName());
        patients.findByAccountId(user.getAccount().getId()).ifPresent(patient -> {
            profile.put("fullName", patient.getFullName());
            profile.put("bloodGroup", patient.getBloodGroup());
            profile.put("emergencyContact", patient.getEmergencyContact());
        });
        doctors.findByAccountId(user.getAccount().getId()).ifPresent(doctor -> {
            profile.put("fullName", doctor.getFullName() == null ? "Doctor" : doctor.getFullName());
            profile.put("specialization", doctor.getSpecialization());
            profile.put("consultationFee", doctor.getConsultationFee());
            profile.put("yearsOfExperience", doctor.getYearsOfExperience());
            profile.put("registrationNumber", doctor.getRegistrationNumber());
            profile.put("certificateUploaded", certificates.existsById(user.getAccount().getId()));
            var state=approvals.state(user.getAccount());
            profile.put("doctorApplicationStatus",state.status());
            profile.put("rejectionReason",state.reason());
        });
        return profile;
    }

}
