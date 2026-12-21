package com.learning.carelink.billing.application;

import java.math.BigDecimal;

public interface PaymentGateway {
    record Result(String gateway,String reference) {}
    Result capture(String key,BigDecimal amount,String currency);
    Result refund(String key,String paymentReference,BigDecimal amount,String currency);
}
