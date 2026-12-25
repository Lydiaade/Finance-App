package com.dto.request;

// A field left out (null) keeps its current value; a blank bank, sort code or account number
// clears it. mainAccount false clears the main account choice.
public record UpdateAccountRequest(
        String name,
        String bankName,
        String accountType,
        String sortCode,
        String accountNumber,
        Boolean mainAccount
) {
}
