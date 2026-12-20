package com.learning.carelink.service;

import com.learning.carelink.dto.RegisterPatientDto;
import com.learning.carelink.dto.RegisterDoctorDto;
import com.learning.carelink.entity.Account;
import com.learning.carelink.entity.AccountEmailCode.Purpose;
import com.learning.carelink.entity.PatientProfile;
import com.learning.carelink.entity.DoctorProfile;
import com.learning.carelink.entity.PendingEmail.Event;
import com.learning.carelink.enums.Role;
import com.learning.carelink.repository.AccountRepository;
import com.learning.carelink.repository.PatientProfileRepository;
import com.learning.carelink.repository.DoctorProfileRepository;
import com.learning.carelink.repository.HospitalRepository;
import com.learning.carelink.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class RegistrationService {
    private final AccountRepository accounts;
    private final PatientProfileRepository patients;
    private final DoctorProfileRepository doctors;
    private final HospitalRepository hospitals;
    private final EmailNotifications notifications;
    private final PasswordEncoder passwords;
    private final GmailRegistrationMailer mail;
    private final JwtService jwt;
    private final TransactionTemplate transactions;
    private final SecureRandom random = new SecureRandom();

    public String register(RegisterPatientDto details) {
        return register(details.getEmail(), details.getPassword(), Role.PATIENT, null, account ->
                patients.save(PatientProfile.builder().account(account)
                        .fullName(details.getFullName()).bloodGroup(details.getBloodGroup())
                        .emergencyContact(details.getEmergencyContact()).build()));
    }

    public String registerDoctor(RegisterDoctorDto details) {
        String hospitalId = details.getHospitalId();
        if (hospitalId != null && !hospitals.existsById(hospitalId)) {
            throw new IllegalArgumentException("Choose a hospital from the CareLink directory.");
        }
        return register(details.getEmail(), details.getPassword(), Role.DOCTOR, hospitalId, account ->
                doctors.save(DoctorProfile.builder().account(account)
                        .fullName(details.getFullName().strip()).specialization(details.getSpecialization().strip())
                        .consultationFee(details.getConsultationFee()).yearsOfExperience(details.getYearsOfExperience()).build()));
    }

    private String register(String address, String password, Role role, String hospitalId, Consumer<Account> createProfile) {
        String email = normalize(address);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("The password must fit within 72 UTF-8 bytes.");
        }

        String code;
        try {
            code = transactions.execute(status -> registerAndIssue(email, password, role, hospitalId, createProfile));
        } catch (DataIntegrityViolationException ex) {
            if (!accounts.existsByEmail(email)) throw ex;
            // A concurrent signup may have inserted the account before this transaction.
            code = transactions.execute(status -> registerAndIssue(email, password, role, hospitalId, createProfile));
        }
        mail.sendVerificationCode(email, code);
        return email;
    }

    private String registerAndIssue(String email, String password, Role role, String hospitalId, Consumer<Account> createProfile) {
        Account account = accounts.findByEmailForUpdate(email).orElse(null);
        if (account != null && (account.isVerified() || !account.isActive() || account.getRole() != role)) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }
        mail.requireConfigured();
        Instant now = Instant.now();
        if (account == null) {
            account = accounts.save(Account.builder()
                    .email(email)
                    .password(passwords.encode(password))
                    .role(role).doctorApproved(role != Role.DOCTOR).hospitalId(hospitalId)
                    .build());
            createProfile.accept(account);
        } else {
            checkRequestLimit(account, now);
            if (role == Role.DOCTOR && hospitalId != null && !hospitalId.equals(account.getHospitalId())) {
                account.assignHospital(hospitalId);
            }
            account.resetPassword(passwords.encode(password));
        }
        return issue(account, now);
    }

    public void resend(String address) {
        mail.requireConfigured();
        String email = normalize(address);
        String code = transactions.execute(status -> {
            Account account = accounts.findByEmailForUpdate(email).orElse(null);
            if (account == null || account.isVerified() || !account.isActive()) return null;
            Instant now = Instant.now();
            checkRequestLimit(account, now);
            return issue(account, now);
        });
        if (code != null) mail.sendVerificationCode(email, code);
    }

    @Transactional
    public boolean verify(String email, String otp) {
        Account account = accounts.findByEmailForUpdate(normalize(email)).orElse(null);
        if (account == null || account.isVerified() || !account.isActive() || !account.hasUsableOtp(Instant.now())) {
            return false;
        }
        String expected = account.getOtpCode();
        String submitted = digest(account, otp);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), submitted.getBytes(StandardCharsets.US_ASCII))) {
            account.recordOtpFailure();
            return false;
        }
        account.verifyEmail();
        notifications.enqueue(account, Event.EMAIL_VERIFIED);
        if (account.getRole() == Role.DOCTOR && !account.isDoctorApproved()) {
            accounts.findByRoleAndActiveTrue(Role.CLINIC_ADMIN).stream().filter(Account::isVerified)
                    .filter(admin -> !admin.isMasterAdmin() && java.util.Objects.equals(admin.getHospitalId(), account.getHospitalId()))
                    .forEach(admin -> notifications.enqueue(admin, Event.DOCTOR_APPLIED));
        }
        return true;
    }

    private String issue(Account account, Instant now) {
        String otp;
        String digest;
        do {
            otp = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
            digest = digest(account, otp);
        } while (digest.equals(account.getOtpCode()));
        account.issueOtp(digest, now);
        return otp;
    }

    private void checkRequestLimit(Account account, Instant now) {
        if (!account.canRequestOtp(now)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many code requests. Try again later.");
        }
    }

    private String digest(Account account, String otp) {
        return jwt.emailCodeDigest(account.getId(), Purpose.REGISTRATION, otp);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
