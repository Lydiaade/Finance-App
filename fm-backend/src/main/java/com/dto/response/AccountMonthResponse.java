package com.dto.response;

import java.math.BigDecimal;
import java.time.YearMonth;

// One account's month. Every transaction falls in exactly one of these, so money in minus money
// out minus moved to savings is how much the balance changed.
public record AccountMonthResponse(
        YearMonth month,
        BigDecimal moneyIn,
        BigDecimal moneyOut,
        BigDecimal movedToSavings
) {
}
