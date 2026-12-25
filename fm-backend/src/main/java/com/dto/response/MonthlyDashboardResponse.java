package com.dto.response;

import java.time.YearMonth;
import java.util.List;

public record MonthlyDashboardResponse(
        YearMonth month,
        MonthSummaryResponse summary,
        List<BudgetGroupResponse> groups,
        List<DashboardTransactionResponse> uncategorised,
        List<DashboardTransactionResponse> typeChecks
) {
}
