package com.learning.carelink.appointment.api;

import java.time.Instant;
import java.util.UUID;

public record VersionedAppointment(UUID id,String status,String patientName,UUID dependentId,String dependentName,String doctorName,UUID slotId,
                                   Instant startsAt,Instant endsAt,String reason,String fee,String currency,String mode) {}
