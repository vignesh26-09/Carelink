package com.learning.carelink.scheduling.api;

import com.learning.carelink.common.security.AccountUserDetails;
import com.learning.carelink.scheduling.application.CheckoutHoldService;
import com.learning.carelink.scheduling.application.CheckoutHoldService.Hold;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/slots/{id}/hold")
@PreAuthorize("hasRole('PATIENT')")
@RequiredArgsConstructor
public class CheckoutHoldController {
    private final CheckoutHoldService holds;

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @io.swagger.v3.oas.annotations.Operation(summary="Hold")
    public Hold hold(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        return holds.hold(user.getAccount().getId(),id);
    }

    @DeleteMapping @ResponseStatus(HttpStatus.NO_CONTENT)
    @io.swagger.v3.oas.annotations.Operation(summary="Release")
    public void release(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id) {
        holds.release(user.getAccount().getId(),id);
    }
}
