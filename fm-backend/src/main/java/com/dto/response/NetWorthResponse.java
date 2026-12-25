package com.dto.response;

import java.math.BigDecimal;

// Every account's balance added up: debts are already negative, so they're taken off.
public record NetWorthResponse(BigDecimal netWorth, int accountCount) {
}
