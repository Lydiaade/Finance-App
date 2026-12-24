package com.dto.response;

import java.math.BigDecimal;

public record MergePreviewResponse(int transactionCount, int ruleCount, BigDecimal monthlyBudget) {
}
