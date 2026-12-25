package com.dto.response;

import com.dto.BudgetPeriod;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

// Everything the Set budgets screen needs for budgets starting in startMonth. Averages cover the
// last three full months. savingsTarget is null when there is no savings segment.
public record BudgetPlanResponse(
        YearMonth startMonth,
        BigDecimal availableIncomeAverage,
        boolean carryOverBudgets,
        Line savingsTarget,
        List<Line> lines
) {

    // budget fields are null when the segment has no budget in force at startMonth.
    public record Line(
            int segmentId,
            String segmentName,
            String groupName,
            BigDecimal averageLastThreeMonths,
            BigDecimal monthlyAmount,
            BigDecimal enteredAmount,
            BudgetPeriod period
    ) {
    }
}
