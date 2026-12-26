package com.dto.response;

import com.dto.BankAccountType;

import java.math.BigDecimal;
import java.util.List;

// One account across a year: its balance at the end of each month (null where there's no data, or
// the month hasn't happened), at the start of the year, and at the end (today's balance for the
// current year). owed is a credit card or loan, which the chart doesn't draw.
public record YearAccountResponse(
        int id,
        String name,
        BankAccountType type,
        boolean owed,
        List<BigDecimal> balances,
        BigDecimal startBalance,
        BigDecimal endBalance,
        BigDecimal change
) {
}
