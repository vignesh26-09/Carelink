package com.learning.carelink.notification.api;

import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.notification.application.EventStreams;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
public class EventController {
    private final EventStreams streams;
    @GetMapping(value="/api/v1/events",produces=MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@AuthenticationPrincipal AccountUserDetails user,@RequestHeader("Authorization") String bearer,
            @RequestHeader(value="Last-Event-ID",required=false) String lastEventId,HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
        response.setHeader("X-Accel-Buffering","no");
        return streams.open(user,bearer.substring(7),lastEventId);
    }
}
