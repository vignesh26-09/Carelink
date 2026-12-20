package com.learning.carelink.common.config;

import com.learning.carelink.account.domain.Account;
import com.learning.carelink.scheduling.domain.AvailabilitySlot;
import com.learning.carelink.doctor.domain.DoctorProfile;
import com.learning.carelink.account.domain.Role;
import com.learning.carelink.account.domain.AccountRepository;
import com.learning.carelink.scheduling.domain.AvailabilitySlotRepository;
import com.learning.carelink.doctor.domain.DoctorProfileRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("local")
@RequiredArgsConstructor
public class AccountBootstrap implements ApplicationRunner {
    private final AccountRepository accounts;
    private final DoctorProfileRepository doctors;
    private final AvailabilitySlotRepository slots;
    private final PasswordEncoder passwords;
    private final CarelinkProperties properties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.seed().ownerAddress().isBlank()) createOwner();
        if (properties.seed().demoDoctors()) {
            demoDoctor("cardiology@demo.carelink.test", "Ananya Rao", "Cardiology", 12, "1500");
            demoDoctor("dermatology@demo.carelink.test", "Vikram Shah", "Dermatology", 8, "1200");
            demoDoctor("general@demo.carelink.test", "Meera Iyer", "General medicine", 10, "800");
        }
    }

    private void createOwner() {
        String email = properties.seed().ownerAddress().strip().toLowerCase(Locale.ROOT);
        var existing = accounts.findByEmail(email);
        if (existing.isPresent() && existing.get().isMasterAdmin()) return;
        if (existing.isPresent() || accounts.existsByMasterAdminTrue()) {
            throw new IllegalStateException("The master administrator requires an unused address or the existing master account.");
        }

        // The owner can receive a sign-in code. No initial password is shared or logged.
        accounts.save(Account.builder().email(email).password(privatePassword()).role(Role.CLINIC_ADMIN)
                .verified(true).masterAdmin(true).build());
    }

    private void demoDoctor(String email, String name, String specialty, int experience, String fee) {
        Account account = accounts.findByEmail(email).orElseGet(() -> accounts.save(Account.builder()
                .email(email).password(privatePassword()).role(Role.DOCTOR).verified(true).build()));
        if (!account.canPractice()) return;
        DoctorProfile doctor = doctors.findByAccountId(account.getId()).orElseGet(() -> doctors.save(
                DoctorProfile.builder().account(account).fullName(name).specialization(specialty)
                        .consultationFee(new BigDecimal(fee)).yearsOfExperience(experience).build()));
        LocalDateTime firstSlot = LocalDateTime.now().toLocalDate().plusDays(1).atTime(10, 0);
        for (int day = 0; day < 3; day++) {
            LocalDateTime start = firstSlot.plusDays(day);
            if (!slots.existsOverlapping(doctor.getId(), start, start.plusMinutes(30))) {
                slots.save(AvailabilitySlot.builder().doctor(doctor).startTime(start)
                        .endTime(start.plusMinutes(30)).build());
            }
        }
    }

    private String privatePassword() {
        return passwords.encode(UUID.randomUUID().toString());
    }
}
