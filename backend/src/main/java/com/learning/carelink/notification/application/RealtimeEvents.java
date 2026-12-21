package com.learning.carelink.notification.application;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RealtimeEvents {
    private final JdbcTemplate jdbc;
    public void user(long account,String type) {
        jdbc.update("INSERT INTO realtime_events(recipient_id,event_type) VALUES (?,?)",account,type);
    }
    public void hospital(String hospital,String type) {
        jdbc.update("INSERT INTO realtime_events(hospital_id,event_type) SELECT id,? FROM hospitals WHERE id=?",type,hospital);
    }
}
