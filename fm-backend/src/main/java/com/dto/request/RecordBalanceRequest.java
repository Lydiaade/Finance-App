package com.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RecordBalanceRequest(BigDecimal balance, LocalDate balanceDate) {
}
