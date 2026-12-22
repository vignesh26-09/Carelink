package com.learning.carelink.consultation.api;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
public record CarePlanDto(
    @NotBlank @Size(max=5000) String diagnosis,
    @NotNull @Size(max=30) List<@Valid Medicine> medicines,
    boolean inPersonRequired,
    @Size(max=2000) String referralNote,
    @NotNull Outcome outcome,
    @Size(max=5000) String notes,
    @Size(max=16) String icd10Code,
    @FutureOrPresent java.time.LocalDate followUpDate
) {
    public CarePlanDto(String diagnosis,List<Medicine> medicines,boolean inPersonRequired,String referralNote,Outcome outcome) {
        this(diagnosis,medicines,inPersonRequired,referralNote,outcome,null,null,null);
    }
    public enum Outcome { NOT_RECORDED, FOLLOW_UP, IMPROVED, RECOVERED }
    public record Medicine(
        @NotBlank @Size(max=120) String name,
        @NotBlank @Size(max=500) String instructions,
        @Min(1) @Max(1000) int quantity,
        @NotNull @DecimalMin("0.00") @DecimalMax("100000.00") @Digits(integer=6, fraction=2) BigDecimal unitPrice,
        @Size(max = 40) String morningDose,
        @Size(max = 40) String afternoonDose,
        @Size(max = 40) String nightDose,
        MealTiming mealTiming
    ) {}
    public enum MealTiming { BEFORE_MEAL, WITH_MEAL, AFTER_MEAL }
}
