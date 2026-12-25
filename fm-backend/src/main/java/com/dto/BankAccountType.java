package com.dto;

public enum BankAccountType {
    CURRENT,
    CREDIT_CARD,
    SAVINGS,
    ISA,
    INVESTMENTS,
    PENSION,
    LOAN;

    // Money already held as savings: a Savings-role transfer on one of these isn't new saving.
    public boolean holdsSavings() {
        return this == SAVINGS || this == ISA || this == INVESTMENTS || this == PENSION;
    }

    // Accounts saved before these types existed were DEBIT or CREDIT.
    public static BankAccountType fromStored(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        switch (value.trim().toUpperCase()) {
            case "DEBIT":
                return CURRENT;
            case "CREDIT":
                return CREDIT_CARD;
            default:
                return valueOf(value.trim().toUpperCase());
        }
    }
}
