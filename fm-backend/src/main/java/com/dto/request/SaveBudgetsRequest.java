package com.dto.request;

import com.dto.BudgetPeriod;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

// Several budgets from one month, saved together. carryOverBudgets is left unchanged when null.
public record SaveBudgetsRequest(YearMonth startMonth, Boolean carryOverBudgets, List<Entry> budgets) {

    public record Entry(Integer segmentId, BigDecimal amount, BudgetPeriod period) {
    }
}
