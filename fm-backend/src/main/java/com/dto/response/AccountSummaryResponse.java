package com.dto.response;

import com.dto.BankAccountType;
import com.dto.IsaKind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

// An account on the Accounts page: its balance worked out from the balance entered on
// balanceFromDate, and when a file was last imported into it (null if never).
public record AccountSummaryResponse(
        int id,
        String name,
        String bankName,
        BankAccountType accountType,
        IsaKind isaKind,
        boolean mainAccount,
        BigDecimal balance,
        BigDecimal balanceFrom,
        LocalDate balanceFromDate,
        LocalDateTime lastImportedAt
) {
}
