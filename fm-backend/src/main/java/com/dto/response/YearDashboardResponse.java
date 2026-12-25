package com.dto.response;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

// Twelve months from start. monthsSoFar is how many have started. Net worth at the end is the
// Accounts screen's total for the current year; the change only counts accounts with a balance at
// both ends, and changes says what made it up. summary and spendingBudget are the months so far
// added together.
public record YearDashboardResponse(
        YearMonth start,
        List<YearMonth> months,
        int monthsSoFar,
        List<YearAccountResponse> accounts,
        BigDecimal netWorthStart,
        BigDecimal netWorthEnd,
        BigDecimal netWorthChange,
        List<NetWorthChangeResponse> changes,
        List<MonthSummaryResponse> monthTotals,
        MonthSummaryResponse summary,
        BigDecimal spendingBudget,
        List<YearSegmentSpendingResponse> segments
) {
}
