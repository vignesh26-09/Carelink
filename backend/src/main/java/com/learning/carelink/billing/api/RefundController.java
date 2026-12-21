package com.learning.carelink.billing.api;

import com.learning.carelink.billing.application.RefundService;
import com.learning.carelink.common.security.AccountUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/api/v1/admin/invoices")
@PreAuthorize("hasRole('HOSPITAL_ADMIN')")
public class RefundController {
    private final RefundService refunds;
    public record Request(@NotBlank @Size(max=255) String reason) {}
    @PostMapping("/{id}/refund")
    public RefundService.Refund refund(@AuthenticationPrincipal AccountUserDetails user,@PathVariable UUID id,@Valid @RequestBody Request request) {
        return refunds.refund(user.getAccount(),id,request.reason());
    }
}
