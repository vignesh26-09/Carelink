package com.learning.carelink.controller;
import com.learning.carelink.dto.AuthResponseDto;
import com.learning.carelink.dto.RegisterPatientDto;
import com.learning.carelink.dto.RegisterDoctorDto;
import com.learning.carelink.service.AuthService;
import com.learning.carelink.service.RegistrationService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import com.learning.carelink.dto.LoginRequestDto;
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final RegistrationService registrations;
    private final com.learning.carelink.repository.PatientProfileRepository patients;
    private final com.learning.carelink.repository.DoctorProfileRepository doctors;
    private final com.learning.carelink.repository.DoctorCertificateRepository certificates;

    @org.springframework.web.bind.annotation.GetMapping("/me")
    public java.util.Map<String, Object> me(
            @org.springframework.security.core.annotation.AuthenticationPrincipal com.learning.carelink.security.AccountUserDetails user) {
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
        });
        return profile;
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {}
    public record OtpVerification(@NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Pattern(regexp = "[0-9]{6}") String otp) {}

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> registerPatient(@Valid @RequestBody RegisterPatientDto dto) {
        String email = registrations.register(dto);
        return ResponseEntity.accepted().body(Map.of("email", email, "message", "Check your email for the verification code."));
    }

    @PostMapping("/verify-otp")
    public Map<String, String> verifyOtp(@Valid @RequestBody OtpVerification request) {
        if (!registrations.verify(request.email(), request.otp())) {
            throw new IllegalArgumentException("The verification code is invalid or expired.");
        }
        return Map.of("message", "Email verified. You can now sign in.");
    }

    @PostMapping("/register-doctor")
    public ResponseEntity<Map<String, String>> registerDoctor(@Valid @RequestBody RegisterDoctorDto dto) {
        String email = registrations.registerDoctor(dto);
        return ResponseEntity.accepted().body(Map.of("email", email, "message", "Check your email for the verification code."));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<Map<String, String>> resendOtp(@Valid @RequestBody EmailRequest request) {
        registrations.resend(request.email());
        return ResponseEntity.accepted().body(Map.of("message", "If your account needs verification, a new code has been requested."));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponseDto> login(@Valid @RequestBody LoginRequestDto dto) {
        return ResponseEntity.ok(authService.login(dto));
    }
    
    
}
