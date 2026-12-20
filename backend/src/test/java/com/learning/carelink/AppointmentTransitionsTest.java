package com.learning.carelink;

import com.learning.carelink.appointment.domain.Appointment;
import com.learning.carelink.appointment.domain.AppointmentTransitions;
import com.learning.carelink.appointment.domain.AppointmentStatus;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static com.learning.carelink.appointment.domain.AppointmentStatus.*;
import static org.assertj.core.api.Assertions.*;

class AppointmentTransitionsTest {
    @Test void checksEveryOrderedPairOfStates() {
        var expected=Map.of(
            PENDING,Set.of(CONFIRMED,CANCELLED,EXPIRED,RESCHEDULED),
            REQUESTED,Set.of(CONFIRMED,CANCELLED,EXPIRED,RESCHEDULED),
            CONFIRMED,Set.of(CHECKED_IN,IN_PROGRESS,CANCELLED,NO_SHOW,RESCHEDULED),
            CHECKED_IN,Set.of(IN_PROGRESS,CANCELLED,NO_SHOW),
            IN_PROGRESS,Set.of(COMPLETED,CANCELLED));
        for(var from:AppointmentStatus.values()) {
            for(var to:AppointmentStatus.values()) {
                var visit=Appointment.builder().status(from).build();
                if (expected.getOrDefault(from,Set.of()).contains(to)) {
                    AppointmentTransitions.transition(visit,to);
                    assertThat(visit.getStatus()).isEqualTo(to);
                } else {
                    assertThatThrownBy(()->AppointmentTransitions.transition(visit,to)).isInstanceOf(IllegalArgumentException.class);
                    assertThat(visit.getStatus()).isEqualTo(from);
                }
            }
        }
    }
}
