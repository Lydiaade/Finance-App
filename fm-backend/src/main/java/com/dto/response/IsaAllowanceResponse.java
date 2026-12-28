package com.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// One tax year's ISA allowance and how much new money has gone in. allowance is null until it's
// entered for the year, with suggestedAllowance taken from the latest earlier year. isaAccounts is
// what went into each ISA; paidInWithoutAccount is money counted by its segment, which doesn't say
// which ISA it went to. The Lifetime ISA limit is part of the allowance, and works the same way.
public record IsaAllowanceResponse(
        int startYear,
        String label,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal allowance,
        BigDecimal suggestedAllowance,
        BigDecimal paidIn,
        BigDecimal left,
        List<String> countingSegments,
        List<IsaAccountPaidInResponse> isaAccounts,
        BigDecimal paidInWithoutAccount,
        BigDecimal lifetimeLimit,
        BigDecimal suggestedLifetimeLimit,
        BigDecimal lifetimePaidIn,
        BigDecimal lifetimeLeft
) {
}
