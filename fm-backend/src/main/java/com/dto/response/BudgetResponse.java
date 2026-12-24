package com.dto.response;

import com.dto.SegmentBudget;

import java.math.BigDecimal;
import java.time.YearMonth;

public record BudgetResponse(int segmentId, String segmentName, BigDecimal monthlyAmount, YearMonth startMonth) {

    public static BudgetResponse from(SegmentBudget budget) {
        return new BudgetResponse(
                budget.getSegment().getId(),
                budget.getSegment().getName(),
                budget.getMonthlyAmount(),
                YearMonth.from(budget.getStartMonth()));
    }
}
