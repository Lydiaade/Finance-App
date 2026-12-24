package com.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AccountBalanceResponse(BigDecimal openingBalance, LocalDate openingBalanceDate, BigDecimal currentBalance) {
}
