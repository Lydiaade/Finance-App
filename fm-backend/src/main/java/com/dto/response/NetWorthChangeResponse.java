package com.dto.response;

import java.math.BigDecimal;

// One line of what changed net worth over a year.
public record NetWorthChangeResponse(String label, BigDecimal amount) {
}
