package com.dto.response;

// Money out of one account and the same amount into another within a few days.
public record TransferSuggestionResponse(TransactionRowResponse out, TransactionRowResponse in) {
}
