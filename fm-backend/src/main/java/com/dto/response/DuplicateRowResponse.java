package com.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DuplicateRowResponse(int rowNumber, LocalDate date, BigDecimal amount, String category, String paid_to, String memo) {
}
