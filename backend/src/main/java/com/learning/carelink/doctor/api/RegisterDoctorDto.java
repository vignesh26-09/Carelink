package com.learning.carelink.doctor.api;
import java.math.BigDecimal;

import jakarta.validation.constraints.*;

import lombok.*;
@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class RegisterDoctorDto {
    @NotBlank @Size(max=100)
    private String fullName;
    @NotBlank(message = "Email is required")
    @Email
    @Size(max=254)
    private String email;

    @NotBlank(message="password is required")
    @Size(min=12,max=72)
    private String password;
    @NotBlank(message="Specialization is required")
    @Size(max=120)
    private String specialization;

    
    
    @NotNull(message = "Consultation fee is required")
    @Positive(message = "Fee must be positive")
    @DecimalMax("100000.00") @Digits(integer=6, fraction=2)
    private BigDecimal consultationFee;

    @NotNull(message = "Years of experience required")
    @PositiveOrZero
    private Integer yearsOfExperience;

    @Size(max = 255)
    private String hospitalId;


}
