package com.dto.response;

public record UpdateTransactionTypeResponse(
        TransactionResponse transaction,
        int updatedTransactionCount
) {
}
