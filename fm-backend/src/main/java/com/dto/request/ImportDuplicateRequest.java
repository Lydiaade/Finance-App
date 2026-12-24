package com.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ImportDuplicateRequest(LocalDate date, BigDecimal amount, String category, String paid_to, String memo) {
}
