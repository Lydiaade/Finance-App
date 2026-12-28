package com.dto.request;

// A field left out (null) keeps its current value; a blank bank, sort code, account number or kind of
// ISA clears it. mainAccount false clears the main account choice.
public record UpdateAccountRequest(
        String name,
        String bankName,
        String accountType,
        String sortCode,
        String accountNumber,
        Boolean mainAccount,
        String isaKind
) {
    public UpdateAccountRequest(String name, String bankName, String accountType, String sortCode, String accountNumber, Boolean mainAccount) {
        this(name, bankName, accountType, sortCode, accountNumber, mainAccount, null);
    }
}
