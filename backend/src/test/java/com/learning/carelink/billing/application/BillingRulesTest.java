package com.learning.carelink.billing.application;

import com.learning.carelink.consultation.api.CarePlanDto;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class BillingRulesTest {
    @Test void taxIsRoundedPerLine() {
        var medicine=new CarePlanDto.Medicine("Synthetic medicine","Test",1,new BigDecimal("0.05"),null,null,null,null);
        var totals=InvoiceTotals.calculate(new BigDecimal("0.05"),java.util.List.of(medicine),new BigDecimal("0.1"));
        assertThat(totals.tax()).isEqualByComparingTo("0.02");assertThat(totals.total()).isEqualByComparingTo("0.12");
    }
    @Test void signatureUsesOriginalBytes() throws Exception {
        byte[] body="{\"event\":\"payment.captured\"}".getBytes(StandardCharsets.UTF_8);
        String secret="synthetic-webhook-test-key";
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        String signature=HexFormat.of().formatHex(mac.doFinal(body));
        assertThat(RazorpayWebhook.valid(body,signature,secret)).isTrue();
        assertThat(RazorpayWebhook.valid("{}".getBytes(StandardCharsets.UTF_8),signature,secret)).isFalse();
    }
}
