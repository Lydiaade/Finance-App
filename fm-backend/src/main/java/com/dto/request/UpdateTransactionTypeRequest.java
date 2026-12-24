package com.dto.request;

import com.dto.TransactionType;

// Body for PATCH /transactions/transaction/{id}/type. Like the segment edit, the payee rule is
// always saved; applyToExisting only controls whether the payee's other transactions change too.
public record UpdateTransactionTypeRequest(
        TransactionType type,
        boolean applyToExisting
) {
}
