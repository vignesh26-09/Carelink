package com.learning.carelink.appointment.domain;

import com.learning.carelink.appointment.domain.AppointmentStatus;
import java.util.Set;
import static com.learning.carelink.appointment.domain.AppointmentStatus.*;

public final class AppointmentTransitions {
    private AppointmentTransitions() {}

    public static Set<AppointmentStatus> allowedFrom(AppointmentStatus current) {
        return switch (current) {
            case PENDING, REQUESTED -> Set.of(CONFIRMED,CANCELLED,EXPIRED,RESCHEDULED);
            case CONFIRMED -> Set.of(CHECKED_IN,IN_PROGRESS,CANCELLED,NO_SHOW,RESCHEDULED);
            case CHECKED_IN -> Set.of(IN_PROGRESS,CANCELLED,NO_SHOW);
            case IN_PROGRESS -> Set.of(COMPLETED,CANCELLED);
            case COMPLETED,CANCELLED,NO_SHOW,EXPIRED,RESCHEDULED -> Set.of();
        };
    }

    public static void transition(Appointment appointment,AppointmentStatus target) {
        if (!allowedFrom(appointment.getStatus()).contains(target))
            throw new IllegalArgumentException("This appointment cannot change to "+target.name()+".");
        appointment.setStatus(target);
    }
}
