package com.dto;

import java.math.BigDecimal;

public enum TransactionType {
    INCOME,
    SPENDING,
    TRANSFER;

    // Used until a type is set on the transaction or learned from its payee. A positive card
    // purchase is a refund, which reduces spending rather than counting as income.
    public static TransactionType defaultFor(BigDecimal amount, String category) {
        if (amount == null || amount.signum() <= 0) {
            return SPENDING;
        }
        return "Card Purchase".equalsIgnoreCase(category) ? SPENDING : INCOME;
    }
}
