package com.learning.carelink.billing.api;

import com.learning.carelink.billing.application.RazorpayWebhook;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
public class PaymentWebhookController {
    private final RazorpayWebhook webhook;
    @PostMapping("/api/v1/payments/razorpay/webhook") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(@RequestBody byte[] body,@RequestHeader("X-Razorpay-Signature") String signature,@RequestHeader("X-Razorpay-Event-Id") String eventId) {
        webhook.receive(body,signature,eventId);
    }
}
