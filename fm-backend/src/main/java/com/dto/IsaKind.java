package com.dto;

// The kind of ISA a Savings or Investments account is. NOT_SET is for accounts that were the old ISA
// account type, until their kind is chosen; it still counts as an ISA.
public enum IsaKind {
    CASH,
    HELP_TO_BUY,
    STOCKS_AND_SHARES,
    LIFETIME,
    NOT_SET;

    // Cash, Help to Buy and Lifetime ISAs hold savings; stocks and shares and Lifetime ISAs hold
    // investments.
    public boolean canBe(BankAccountType type) {
        switch (this) {
            case CASH:
            case HELP_TO_BUY:
                return type == BankAccountType.SAVINGS;
            case STOCKS_AND_SHARES:
                return type == BankAccountType.INVESTMENTS;
            default:
                return type == BankAccountType.SAVINGS || type == BankAccountType.INVESTMENTS;
        }
    }
}
