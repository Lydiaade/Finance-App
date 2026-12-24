package com.dto.request;

import java.math.BigDecimal;
import java.time.YearMonth;

public record SetBudgetRequest(BigDecimal monthlyAmount, YearMonth startMonth) {
}
