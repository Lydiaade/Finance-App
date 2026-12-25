package com.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// One tax year's ISA allowance and how much new money has gone in. allowance is null until it's
// entered for the year, with suggestedAllowance taken from the latest earlier year.
public record IsaAllowanceResponse(
        int startYear,
        String label,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal allowance,
        BigDecimal suggestedAllowance,
        BigDecimal paidIn,
        BigDecimal left,
        List<String> countingSegments
) {
}
