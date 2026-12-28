package com.dto.request;

import java.math.BigDecimal;

public record NewBankAccountRequest(
        String name,
        String sortCode,
        String accountNumber,
        BigDecimal currentBalance,
        String accountType,
        String accountBank,
        String currency,
        String balanceDate,
        Boolean isMainAccount,
        String isaKind
) {
    // Before ISAs were a kind of Savings or Investments account.
    public NewBankAccountRequest(String name, String sortCode, String accountNumber, BigDecimal currentBalance, String accountType,
                                 String accountBank, String currency, String balanceDate, Boolean isMainAccount) {
        this(name, sortCode, accountNumber, currentBalance, accountType, accountBank, currency, balanceDate, isMainAccount, null);
    }
}
