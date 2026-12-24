package com.dto.response;

import java.math.BigDecimal;

// savingsRate is saved divided by take-home pay, or null when there was no take-home pay.
public record MonthSummaryResponse(
        BigDecimal takeHomePay,
        BigDecimal otherIncome,
        BigDecimal tithe,
        BigDecimal availableIncome,
        BigDecimal spending,
        BigDecimal saved,
        BigDecimal leftOver,
        BigDecimal savingsRate
) {
}
