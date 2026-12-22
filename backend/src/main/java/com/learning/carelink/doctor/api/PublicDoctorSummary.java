package com.learning.carelink.doctor.api;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PublicDoctorSummary(UUID id,UUID membershipId,String name,String specialty,String hospital,List<String> languages,
                                  String fee,String currency,Integer experience,String photo,LocalDate nextAvailableDate,List<String> modes) {}
