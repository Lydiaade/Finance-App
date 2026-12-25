package com.dto.request;

// Replaces the account's details: a blank bank, sort code or account number clears it.
// mainAccount null leaves the main account choice as it is.
public record UpdateAccountRequest(
        String name,
        String bankName,
        String accountType,
        String sortCode,
        String accountNumber,
        Boolean mainAccount
) {
}
