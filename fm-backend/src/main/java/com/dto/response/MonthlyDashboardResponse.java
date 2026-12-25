package com.dto.response;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

public record MonthlyDashboardResponse(
        YearMonth month,
        MonthSummaryResponse summary,
        List<BudgetGroupResponse> groups,
        List<TransactionRowResponse> uncategorised,
        List<TransactionRowResponse> typeChecks,
        LocalDate latestImportDate
) {

    public MonthlyDashboardResponse(YearMonth month, MonthSummaryResponse summary, List<BudgetGroupResponse> groups,
                                    List<TransactionRowResponse> uncategorised, List<TransactionRowResponse> typeChecks) {
        this(month, summary, groups, uncategorised, typeChecks, null);
    }
}
