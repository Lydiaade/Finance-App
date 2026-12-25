package com.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NewMoveRequest(Integer fromAccountId, Integer toAccountId, BigDecimal amount, LocalDate date) {
}
