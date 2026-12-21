package com.learning.carelink.billing.application;

import com.learning.carelink.consultation.api.CarePlanDto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

public record InvoiceTotals(BigDecimal subtotal,BigDecimal tax,BigDecimal total,List<BigDecimal> lineTaxes) {
    public static InvoiceTotals calculate(BigDecimal fee,List<CarePlanDto.Medicine> medicines,BigDecimal rate) {
        var amounts=new java.util.ArrayList<BigDecimal>();
        amounts.add(fee);
        for(var medicine:medicines) amounts.add(medicine.unitPrice().multiply(BigDecimal.valueOf(medicine.quantity())));
        var taxes=amounts.stream().map(amount->amount.multiply(rate).setScale(2,RoundingMode.HALF_UP)).toList();
        BigDecimal subtotal=amounts.stream().reduce(BigDecimal.ZERO,BigDecimal::add).setScale(2,RoundingMode.UNNECESSARY);
        BigDecimal tax=taxes.stream().reduce(BigDecimal.ZERO,BigDecimal::add);
        return new InvoiceTotals(subtotal,tax,subtotal.add(tax),taxes);
    }
}
