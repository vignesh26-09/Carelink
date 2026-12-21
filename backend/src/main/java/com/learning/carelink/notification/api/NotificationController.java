package com.learning.carelink.notification.api;

import com.learning.carelink.common.api.PageResponse;
import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.notification.application.NotificationCenter;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationCenter center;
    @GetMapping
    public PageResponse<NotificationCenter.Item> list(@AuthenticationPrincipal AccountUserDetails user,@RequestParam(defaultValue="false") boolean unread,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return center.list(user.getAccount().getId(),unread,page,size);
    }
    @GetMapping("/unread-count")
    public Map<String,Long> count(@AuthenticationPrincipal AccountUserDetails user) {return Map.of("unread",center.unread(user.getAccount().getId()));}
    @PatchMapping("/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {center.read(user.getAccount().getId(),id);}
    @PostMapping("/read-all") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@AuthenticationPrincipal AccountUserDetails user) {center.readAll(user.getAccount().getId());}
}
