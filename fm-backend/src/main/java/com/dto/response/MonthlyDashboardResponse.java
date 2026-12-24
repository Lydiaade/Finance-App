package com.dto.response;

import com.dto.Transaction;

import java.time.YearMonth;
import java.util.List;

public record MonthlyDashboardResponse(
        YearMonth month,
        MonthSummaryResponse summary,
        List<BudgetGroupResponse> groups,
        List<Transaction> uncategorised,
        List<Transaction> typeChecks
) {
}
